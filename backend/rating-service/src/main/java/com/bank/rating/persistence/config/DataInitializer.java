package com.bank.rating.persistence.config;

import com.bank.rating.persistence.model.*;
import com.bank.rating.persistence.repository.*;
import com.bank.rating.persistence.support.ClassificationCategoryRuleAdapter;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.*;

/**
 * 从 classification-category.json / grade-levels.json 加载规则与等级主数据。
 * 重置数据：docker compose down -v && docker compose up -d mongodb，然后重启 rating-service
 */
@Configuration
public class DataInitializer {

    private static final String CLASSIFICATION_RESOURCE = "classification-category.json";
    private static final String GRADE_LEVELS_RESOURCE = "grade-levels.json";

    @Bean
    CommandLineRunner seed(
            ClassificationCategoryRepository categoryRepo,
            FieldSchemaRepository fieldSchemaRepo,
            RuleSetRepository ruleSetRepo,
            RuleRepository ruleRepo,
            ScoreMappingRepository scoreMappingRepo,
            RiskLevelConfigRepository riskLevelConfigRepo,
            CityRepository cityRepo,
            BranchRepository branchRepo) {
        return args -> {
            try {
                ensureCities(cityRepo);
            } catch (IOException ex) {
                throw new IllegalStateException("无法加载 cities-seed.json", ex);
            }
            if (branchRepo.count() == 0) {
                seedBranches(branchRepo);
            }
            ensureExtraFieldSchemas(fieldSchemaRepo);
            repairReferralChannelLabels(fieldSchemaRepo);
            repairDateOfBirthFieldLabels(fieldSchemaRepo, ruleRepo);
            unlockLocalRegulationAsBusiness(ruleRepo);
            ensureLocalRegulationInvolvedSemantics(fieldSchemaRepo, ruleRepo);
            clearRegulatoryLockedFlag(ruleRepo);
            if (ruleSetRepo.count() > 0) {
                ensureExtraBusinessRules(ruleRepo, ruleSetRepo);
                ensureEmailDomainScoreRule(ruleRepo, ruleSetRepo);
                ensureDefaultEnumScores(ruleRepo);
                return;
            }

            Map<String, RiskLevelConfigDocument> gradesByCode;
            try {
                if (riskLevelConfigRepo.count() == 0) {
                    gradesByCode = seedRiskLevelConfigs(riskLevelConfigRepo);
                } else {
                    gradesByCode = indexGrades(riskLevelConfigRepo.findAll());
                }
            } catch (IOException ex) {
                throw new IllegalStateException("无法加载 " + GRADE_LEVELS_RESOURCE, ex);
            }

            List<ClassificationCategoryDocument> categories;
            if (categoryRepo.count() == 0) {
                try {
                    categories = loadClassificationCategories();
                } catch (IOException ex) {
                    throw new IllegalStateException("无法加载 " + CLASSIFICATION_RESOURCE, ex);
                }
                categoryRepo.saveAll(categories);
            } else {
                categories = categoryRepo.findByValidStatusOrderByRatingInputFieldCodeAsc(1);
            }

            syncDerivedRules(categories, fieldSchemaRepo, ruleRepo, ruleSetRepo);

            if (scoreMappingRepo.count() == 0) {
                seedScoreMappings(scoreMappingRepo, gradesByCode);
            }
            ensureExtraBusinessRules(ruleRepo, ruleSetRepo);
            ensureEmailDomainScoreRule(ruleRepo, ruleSetRepo);
            ensureDefaultEnumScores(ruleRepo);
        };
    }

    /**
     * DATE_OF_BIRTH 实为年龄分段枚举，勿与真正的出生日期字段 dateOfBirth 同名。
     */
    private void repairDateOfBirthFieldLabels(FieldSchemaRepository fieldSchemaRepo,
                                              RuleRepository ruleRepo) {
        fieldSchemaRepo.findById("DATE_OF_BIRTH").ifPresent(schema -> {
            if ("出生日期".equals(schema.getDisplayName())
                    || schema.getDisplayName() == null
                    || schema.getDisplayName().isBlank()) {
                schema.setDisplayName("年龄分段");
                fieldSchemaRepo.save(schema);
            }
        });
        ruleRepo.findAll().stream()
                .filter(r -> "DATE_OF_BIRTH".equals(r.getField()) || (r.getId() != null && r.getId().endsWith("_DATE_OF_BIRTH")))
                .forEach(r -> {
                    if ("出生日期".equals(r.getName())) {
                        r.setName("年龄分段");
                        ruleRepo.save(r);
                    }
                });
        // 保证真实出生日期字段展示名正确
        fieldSchemaRepo.findById("dateOfBirth").ifPresent(schema -> {
            if (schema.getDisplayName() == null || schema.getDisplayName().isBlank()) {
                schema.setDisplayName("出生日期");
                fieldSchemaRepo.save(schema);
            }
        });
    }

    /**
     * 获客渠道：中文名应以种子为准（亲友推荐…），不可回退成 code（0/1/2/3）；英文名暂不维护。
     */
    private void repairReferralChannelLabels(FieldSchemaRepository fieldSchemaRepo) {
        Map<String, String> zhByCode = loadReferralChannelChineseByCode();
        if (zhByCode.isEmpty()) {
            return;
        }
        FieldSchemaDocument schema = fieldSchemaRepo.findById("CUSTOMER_REFERRAL_CHANNEL")
                .orElseGet(() -> {
                    FieldSchemaDocument created = new FieldSchemaDocument();
                    created.setFieldKey("CUSTOMER_REFERRAL_CHANNEL");
                    created.setDisplayName("获客渠道");
                    created.setDataType("ENUM");
                    created.setOperators(List.of("EQ", "IN", "NE"));
                    created.setValueSource("classification-category");
                    return created;
                });

        List<EnumItemDocument> items = schema.getEnumItems() != null
                ? new ArrayList<>(schema.getEnumItems())
                : new ArrayList<>();
        Map<String, EnumItemDocument> byCode = new LinkedHashMap<>();
        for (EnumItemDocument item : items) {
            if (item.getCode() != null) {
                byCode.put(item.getCode(), item);
            }
        }
        // 仅有 enumValues、无 enumItems 时补齐
        if (byCode.isEmpty() && schema.getEnumValues() != null) {
            for (String code : schema.getEnumValues()) {
                EnumItemDocument item = new EnumItemDocument();
                item.setCode(code);
                item.setEnabled(true);
                byCode.put(code, item);
            }
        }
        for (Map.Entry<String, String> e : zhByCode.entrySet()) {
            EnumItemDocument item = byCode.computeIfAbsent(e.getKey(), code -> {
                EnumItemDocument created = new EnumItemDocument();
                created.setCode(code);
                created.setEnabled(true);
                return created;
            });
            String zh = item.getLabelChinese();
            if (zh == null || zh.isBlank() || zh.equals(item.getCode())) {
                item.setLabelChinese(e.getValue());
            }
            item.setLabelEnglish(null);
        }
        List<EnumItemDocument> next = new ArrayList<>(byCode.values());
        schema.setEnumItems(next);
        schema.setEnumValues(next.stream()
                .filter(EnumItemDocument::isEnabled)
                .map(EnumItemDocument::getCode)
                .toList());
        fieldSchemaRepo.save(schema);
    }

    private Map<String, String> loadReferralChannelChineseByCode() {
        try {
            return loadClassificationCategories().stream()
                    .filter(c -> "CUSTOMER_REFERRAL_CHANNEL".equals(c.getRatingInputFieldCode()))
                    .findFirst()
                    .map(c -> {
                        Map<String, String> map = new LinkedHashMap<>();
                        if (c.getRatingInputSegmentations() != null) {
                            for (RatingInputSegmentation seg : c.getRatingInputSegmentations()) {
                                if (seg.getRatingInputSegmentationCode() != null
                                        && seg.getRatingInputSegmentationChinese() != null
                                        && !seg.getRatingInputSegmentationChinese().isBlank()) {
                                    map.put(seg.getRatingInputSegmentationCode(),
                                            seg.getRatingInputSegmentationChinese());
                                }
                            }
                        }
                        return map;
                    })
                    .orElse(Map.of());
        } catch (IOException ex) {
            return Map.of();
        }
    }

    /**
     * 监管规则可在本系统编辑：清除历史 locked 标记（分类仍可为 REGULATORY）。
     */
    private void clearRegulatoryLockedFlag(RuleRepository ruleRepo) {
        ruleRepo.findAll().stream()
                .filter(RuleDocument::isLocked)
                .forEach(r -> {
                    r.setLocked(false);
                    ruleRepo.save(r);
                });
    }

    private void ensureExtraFieldSchemas(FieldSchemaRepository fieldSchemaRepo) {
        saveSchemaIfAbsent(fieldSchemaRepo, "idCardNumber", "身份证号码", "STRING",
                List.of("EQ", "CONTAINS"));
        saveSchemaIfAbsent(fieldSchemaRepo, "accountOpenCity", "开户城市码", "STRING",
                List.of("EQ", "IN", "NE"));
        saveSchemaIfAbsent(fieldSchemaRepo, "email", "电子邮箱", "STRING",
                List.of("EQ", "CONTAINS"));
        saveSchemaIfAbsent(fieldSchemaRepo, "emailDomain", "邮箱域名", "STRING",
                List.of("EQ", "IN"));
        saveSchemaIfAbsent(fieldSchemaRepo, "isRemoteAccountOpening", "是否异地开户", "BOOLEAN",
                List.of("EQ"));
        saveSchemaIfAbsent(fieldSchemaRepo, "dateOfBirth", "出生日期", "DATE",
                List.of("EQ", "GTE", "LTE", "BETWEEN"));
        ensureAgeDerivedSchema(fieldSchemaRepo);
        ensureJobTitleSchema(fieldSchemaRepo);
        ensureCommonDemoSchemas(fieldSchemaRepo);
    }

    /** BR-002 / H3：职业枚举主数据（元数据中心与规则依赖 jobTitle）。 */
    private void ensureJobTitleSchema(FieldSchemaRepository fieldSchemaRepo) {
        FieldSchemaDocument job = fieldSchemaRepo.findById("jobTitle").orElseGet(FieldSchemaDocument::new);
        boolean emptyEnums = job.getEnumItems() == null || job.getEnumItems().isEmpty();
        job.setFieldKey("jobTitle");
        if (job.getDisplayName() == null || job.getDisplayName().isBlank()) {
            job.setDisplayName("职业");
        }
        job.setDataType("ENUM");
        job.setOperators(List.of("EQ", "IN", "NE", "NOT_IN"));
        if (emptyEnums) {
            List<EnumItemDocument> items = List.of(
                    enumItem("GENERAL_MANAGER", "总经理", "General Manager"),
                    enumItem("DIRECTOR", "董事/总监", "Director"),
                    enumItem("SENIOR_MANAGER", "高级经理", "Senior Manager"),
                    enumItem("EMPLOYEE", "普通员工", "Employee"),
                    enumItem("SELF_EMPLOYED", "自由职业", "Self-employed"),
                    enumItem("STUDENT", "学生", "Student"),
                    enumItem("RETIRED", "退休", "Retired"),
                    enumItem("OTHER", "其他", "Other"));
            job.setEnumItems(items);
            job.setEnumValues(items.stream().map(EnumItemDocument::getCode).toList());
        } else if (job.getEnumValues() == null || job.getEnumValues().isEmpty()) {
            job.setEnumValues(job.getEnumItems().stream().map(EnumItemDocument::getCode).toList());
        }
        if (job.getValueSource() == null || job.getValueSource().isBlank()) {
            job.setValueSource("metadata");
        }
        fieldSchemaRepo.save(job);
    }

    /** 试算页常用人口字段（classification-category 未覆盖时补齐）。 */
    private void ensureCommonDemoSchemas(FieldSchemaRepository fieldSchemaRepo) {
        if (!fieldSchemaRepo.existsById("gender")) {
            FieldSchemaDocument gender = new FieldSchemaDocument();
            gender.setFieldKey("gender");
            gender.setDisplayName("性别");
            gender.setDataType("ENUM");
            gender.setOperators(List.of("EQ", "IN", "NE"));
            List<EnumItemDocument> items = List.of(
                    enumItem("MALE", "男", "Male"),
                    enumItem("FEMALE", "女", "Female"),
                    enumItem("OTHER", "其他", "Other"));
            gender.setEnumItems(items);
            gender.setEnumValues(items.stream().map(EnumItemDocument::getCode).toList());
            gender.setValueSource("demo");
            fieldSchemaRepo.save(gender);
        }
        saveSchemaIfAbsent(fieldSchemaRepo, "annualIncome", "年收入", "NUMBER",
                List.of("EQ", "GT", "GTE", "LT", "LTE", "BETWEEN"));
        if (!fieldSchemaRepo.existsById("companySize")) {
            FieldSchemaDocument size = new FieldSchemaDocument();
            size.setFieldKey("companySize");
            size.setDisplayName("雇主规模");
            size.setDataType("ENUM");
            size.setOperators(List.of("EQ", "IN", "NE"));
            List<EnumItemDocument> items = List.of(
                    enumItem("MICRO", "微型企业", "Micro"),
                    enumItem("SMALL", "小型企业", "Small"),
                    enumItem("MEDIUM", "中型企业", "Medium"),
                    enumItem("LARGE", "大型企业", "Large"),
                    enumItem("ENTERPRISE", "集团/超大型", "Enterprise"));
            size.setEnumItems(items);
            size.setEnumValues(items.stream().map(EnumItemDocument::getCode).toList());
            size.setValueSource("demo");
            fieldSchemaRepo.save(size);
        }
    }

    private EnumItemDocument enumItem(String code, String zh, String en) {
        EnumItemDocument item = new EnumItemDocument();
        item.setCode(code);
        item.setLabelChinese(zh);
        item.setLabelEnglish(en);
        item.setEnabled(true);
        return item;
    }

    /** 年龄由出生日期/身份证派生，规则仍按 age 数值分段。 */
    private void ensureAgeDerivedSchema(FieldSchemaRepository fieldSchemaRepo) {
        FieldSchemaDocument age = fieldSchemaRepo.findById("age").orElseGet(FieldSchemaDocument::new);
        age.setFieldKey("age");
        age.setDisplayName("年龄（周岁）");
        age.setDataType("NUMBER");
        age.setOperators(List.of("EQ", "NE", "GT", "GTE", "LT", "LTE", "BETWEEN"));
        age.setValueSource("derived");
        fieldSchemaRepo.save(age);
    }

    /**
     * BR-005：地方监管字段取值「涉及 / 未涉及 / 其他」；仅「涉及」命中强制定级。
     */
    private void ensureLocalRegulationInvolvedSemantics(FieldSchemaRepository fieldSchemaRepo,
                                                        RuleRepository ruleRepo) {
        List<String> codes = List.of("涉及", "未涉及", "其他");
        FieldSchemaDocument schema = fieldSchemaRepo.findById("LOCAL_REGULATION_CHECK")
                .orElseGet(FieldSchemaDocument::new);
        schema.setFieldKey("LOCAL_REGULATION_CHECK");
        schema.setDisplayName("地方监管筛查");
        schema.setDataType("ENUM");
        schema.setOperators(List.of("EQ", "IN", "NE"));
        schema.setEnumValues(codes);
        schema.setEnumItems(codes.stream().map(code -> {
            EnumItemDocument item = new EnumItemDocument();
            item.setCode(code);
            item.setLabelChinese(code);
            item.setLabelEnglish(switch (code) {
                case "涉及" -> "Involved";
                case "未涉及" -> "Not Involved";
                default -> "Other";
            });
            item.setEnabled(true);
            return item;
        }).toList());
        schema.setValueSource("business");
        fieldSchemaRepo.save(schema);

        ruleRepo.findAll().stream()
                .filter(r -> r.getId() != null && r.getId().endsWith("_LOCAL_REGULATION_CHECK"))
                .forEach(r -> {
                    r.setRuleType("BLACKLIST_RULE");
                    r.setRuleCategory("BUSINESS");
                    r.setLocked(false);
                    r.setField("LOCAL_REGULATION_CHECK");
                    Object currentValue = r.getCondition() != null ? r.getCondition().get("value") : null;
                    boolean legacyValue = currentValue == null
                            || "I".equals(currentValue)
                            || "N".equals(currentValue)
                            || "U".equals(currentValue)
                            || "未知".equals(String.valueOf(currentValue));
                    if (legacyValue) {
                        r.setCondition(Map.of(
                                "type", "COMPARE",
                                "field", "LOCAL_REGULATION_CHECK",
                                "operator", "EQ",
                                "value", "涉及"));
                    }
                    Map<String, Object> action = r.getAction() != null
                            ? new LinkedHashMap<>(r.getAction())
                            : new LinkedHashMap<>();
                    action.put("type", "FORCE_RISK_LEVEL");
                    action.putIfAbsent("riskLevel", "R4_VERY_HIGH");
                    action.put("stopFurtherEvaluation", true);
                    action.remove("transferLimit");
                    r.setAction(action);
                    if (r.getDescription() == null || r.getDescription().isBlank()
                            || r.getDescription().contains("可配置触发值")) {
                        r.setDescription("地方监管：值为「涉及」时强制当前配置等级并短路；未涉及/其他则继续后续规则");
                    }
                    ruleRepo.save(r);
                });
    }

    /**
     * BR-005：地方监管专项（LOCAL_REGULATION_CHECK）按业务规则维护，不设单独监管编辑权限。
     * 将历史种子的 REGULATORY/locked 纠正为 BUSINESS。
     */
    private void unlockLocalRegulationAsBusiness(RuleRepository ruleRepo) {
        ruleRepo.findAll().stream()
                .filter(r -> r.getId() != null && r.getId().endsWith("_LOCAL_REGULATION_CHECK"))
                .filter(r -> r.isLocked() || "REGULATORY".equals(r.getRuleCategory()))
                .forEach(r -> {
                    r.setRuleCategory("BUSINESS");
                    r.setLocked(false);
                    if (r.getDescription() == null || r.getDescription().isBlank()) {
                        r.setDescription("地方监管专项强制定级；可配置触发值与强制等级");
                    }
                    ruleRepo.save(r);
                });
    }

    private void saveSchemaIfAbsent(FieldSchemaRepository repo, String key, String name,
                                    String dataType, List<String> operators) {
        if (repo.existsById(key)) {
            return;
        }
        FieldSchemaDocument doc = new FieldSchemaDocument();
        doc.setFieldKey(key);
        doc.setDisplayName(name);
        doc.setDataType(dataType);
        doc.setOperators(operators);
        repo.save(doc);
    }

    /**
     * H1：民政部地名库前四位城市种子。空库全量导入；已有库仅补缺失码（不覆盖手工改名）。
     * 来源页：https://dmfw.mca.gov.cn/XzqhVersionPublish.html
     */
    private void ensureCities(CityRepository cityRepo) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        List<CityDocument> seed = mapper.readValue(
                new ClassPathResource("cities-seed.json").getInputStream(),
                new TypeReference<>() {});
        if (cityRepo.count() == 0) {
            cityRepo.saveAll(seed);
            return;
        }
        for (CityDocument city : seed) {
            if (!cityRepo.existsById(city.getCityCode())) {
                cityRepo.save(city);
            }
        }
    }

    private void seedBranches(BranchRepository branchRepo) {
        branchRepo.saveAll(List.of(
                branch("MS001", "上海徐汇支行", "3101", "上海市徐汇区漕溪北路100号", "周一至周五 9:00-17:00"),
                branch("MS002", "深圳福田支行", "4403", "深圳市福田区深南大道2000号", "周一至周五 9:00-17:00"),
                branch("MS003", "北京朝阳支行", "1101", "北京市朝阳区建国路88号", "周一至周五 9:00-17:00")));
    }

    private BranchDocument branch(String mscode, String name, String city, String address, String hours) {
        BranchDocument b = new BranchDocument();
        b.setMscode(mscode);
        b.setBranchName(name);
        b.setCityCode(city);
        b.setAddress(address);
        b.setBusinessHours(hours);
        return b;
    }

    /** BR-005 / BR-006 补充业务规则（幂等）。 */
    private void ensureExtraBusinessRules(RuleRepository ruleRepo, RuleSetRepository ruleSetRepo) {
        RuleSetDocument base = ruleSetRepo.findByCustomerTypeAndStatus("BASE", "ACTIVE").stream()
                .findFirst()
                .orElse(null);
        if (base == null) {
            return;
        }
        String ruleSetId = base.getId();
        List<String> ids = new ArrayList<>(base.getRuleIds() != null ? base.getRuleIds() : List.of());

        if (!ruleRepo.existsById("rule_remote_open")) {
            RuleDocument remote = new RuleDocument();
            remote.setId("rule_remote_open");
            remote.setRuleSetId(ruleSetId);
            remote.setCustomerType("BASE");
            remote.setName("是否异地开户");
            remote.setRuleType("ENUM_SCORE_RULE");
            remote.setPriority(250);
            remote.setEnabled(true);
            remote.setField("isRemoteAccountOpening");
            remote.setEnumScores(List.of(
                    Map.of("value", "true", "score", 3),
                    Map.of("value", "false", "score", 8),
                    Map.of("value", "__DEFAULT__", "score", 0)));
            remote.setRuleCategory("BUSINESS");
            remote.setLocked(false);
            remote.setConfigVersion(1);
            remote.setDescription("户籍前四位与开户城市不一致则异地开户");
            ruleRepo.save(remote);
            ids.add(remote.getId());
        }

        if (!ruleRepo.existsById("rule_special_city_force")) {
            RuleDocument force = new RuleDocument();
            force.setId("rule_special_city_force");
            force.setRuleSetId(ruleSetId);
            force.setCustomerType("BASE");
            force.setName("特殊开户城市强制等级");
            force.setRuleType("BLACKLIST_RULE");
            force.setPriority(5);
            force.setEnabled(true);
            force.setCondition(Map.of(
                    "type", "COMPARE",
                    "field", "accountOpenCity",
                    "operator", "IN",
                    "value", List.of("6501", "5401")));
            force.setAction(Map.of(
                    "type", "FORCE_RISK_LEVEL",
                    "riskLevel", "R3_HIGH",
                    "stopFurtherEvaluation", true));
            force.setRuleCategory("BUSINESS");
            force.setLocked(false);
            force.setConfigVersion(1);
            force.setDescription("开户城市在特殊名单时强制高风险并短路");
            ruleRepo.save(force);
            ids.add(force.getId());
        }

        if (!ruleRepo.existsById("rule_email_domain")) {
            ruleRepo.save(newEmailDomainScoreRule(ruleSetId));
            ids.add("rule_email_domain");
        }

        if (!ruleRepo.existsById("rule_age_job_combo")) {
            ruleRepo.save(newAgeJobComboRule(ruleSetId));
            ids.add("rule_age_job_combo");
        }

        if (!ruleRepo.existsById("rule_job_title")) {
            ruleRepo.save(newJobTitleScoreRule(ruleSetId));
            ids.add("rule_job_title");
        }

        base.setRuleIds(ids);
        ruleSetRepo.save(base);
    }

    /** BR-002：职业枚举得分。 */
    private RuleDocument newJobTitleScoreRule(String ruleSetId) {
        RuleDocument job = new RuleDocument();
        job.setId("rule_job_title");
        job.setRuleSetId(ruleSetId);
        job.setCustomerType("BASE");
        job.setName("职业评分");
        job.setRuleType("ENUM_SCORE_RULE");
        job.setPriority(120);
        job.setEnabled(true);
        job.setField("jobTitle");
        job.setEnumScores(List.of(
                enumScore("GENERAL_MANAGER", 12),
                enumScore("DIRECTOR", 10),
                enumScore("SENIOR_MANAGER", 8),
                enumScore("EMPLOYEE", 5),
                enumScore("SELF_EMPLOYED", 3),
                enumScore("STUDENT", 1),
                enumScore("RETIRED", 4),
                enumScore("OTHER", 2),
                enumScore("__DEFAULT__", 0)));
        job.setRuleCategory("BUSINESS");
        job.setLocked(false);
        job.setConfigVersion(1);
        job.setDescription("按职业枚举取值计分；职业列表在元数据中心维护");
        return job;
    }

    /** 年龄区间 × 职业 组合条件得分示例（COMPOSITE_SCORE_RULE）。 */
    private RuleDocument newAgeJobComboRule(String ruleSetId) {
        RuleDocument combo = new RuleDocument();
        combo.setId("rule_age_job_combo");
        combo.setRuleSetId(ruleSetId);
        combo.setCustomerType("BASE");
        combo.setName("年龄×职业组合得分");
        combo.setRuleType("COMPOSITE_SCORE_RULE");
        combo.setPriority(220);
        combo.setEnabled(true);
        combo.setCondition(Map.of(
                "type", "COMPOSITE_ROWS",
                "rows", List.of(
                        Map.of(
                                "label", "青年学生",
                                "score", -3,
                                "clauses", List.of(
                                        Map.of("field", "age", "operator", "BETWEEN", "value", List.of(18, 25)),
                                        Map.of("field", "jobTitle", "operator", "EQ", "value", "STUDENT"))),
                        Map.of(
                                "label", "壮年管理层",
                                "score", 8,
                                "clauses", List.of(
                                        Map.of("field", "age", "operator", "BETWEEN", "value", List.of(26, 45)),
                                        Map.of("field", "jobTitle", "operator", "IN",
                                                "value", List.of("GENERAL_MANAGER", "DIRECTOR", "SENIOR_MANAGER")))),
                        Map.of(
                                "label", "高龄退休",
                                "score", 5,
                                "clauses", List.of(
                                        Map.of("field", "age", "operator", "GTE", "value", 60),
                                        Map.of("field", "jobTitle", "operator", "EQ", "value", "RETIRED"))))));
        combo.setAction(Map.of("type", "ADD_SCORE"));
        combo.setRuleCategory("BUSINESS");
        combo.setLocked(false);
        combo.setConfigVersion(1);
        combo.setDescription("多字段组合命中时按首条匹配行加分，例如年龄分段与职业同时满足");
        return combo;
    }

    /**
     * BR-004：域名→得分表（gmail=1, 163/qq=2）；纠正旧的单条 CONTAINS 种子。
     * 已是 ENUM_SCORE_RULE 且含域名表时不覆盖业务已改内容。
     */
    private void ensureEmailDomainScoreRule(RuleRepository ruleRepo, RuleSetRepository ruleSetRepo) {
        Optional<RuleSetDocument> baseOpt = ruleSetRepo.findAll().stream()
                .filter(rs -> "BASE".equals(rs.getCustomerType()) && "ACTIVE".equals(rs.getStatus()))
                .findFirst();
        if (baseOpt.isEmpty()) {
            return;
        }
        RuleSetDocument base = baseOpt.get();
        RuleDocument seed = newEmailDomainScoreRule(base.getId());

        ruleRepo.findById("rule_email_domain").ifPresentOrElse(existing -> {
            boolean legacy = !"ENUM_SCORE_RULE".equals(existing.getRuleType())
                    || !"emailDomain".equals(existing.getField())
                    || existing.getEnumScores() == null
                    || existing.getEnumScores().isEmpty();
            if (!legacy) {
                return;
            }
            existing.setRuleType("ENUM_SCORE_RULE");
            existing.setField("emailDomain");
            existing.setName("邮箱域名得分");
            existing.setEnumScores(seed.getEnumScores());
            existing.setCondition(null);
            existing.setAction(null);
            existing.setDescription(seed.getDescription());
            existing.setEnabled(true);
            existing.setRuleCategory("BUSINESS");
            existing.setLocked(false);
            if (existing.getPriority() <= 0) {
                existing.setPriority(260);
            }
            ruleRepo.save(existing);
        }, () -> ruleRepo.save(seed));

        List<String> ids = new ArrayList<>(base.getRuleIds() != null ? base.getRuleIds() : List.of());
        if (!ids.contains("rule_email_domain")) {
            ids.add("rule_email_domain");
            base.setRuleIds(ids);
            ruleSetRepo.save(base);
        }
    }

    private RuleDocument newEmailDomainScoreRule(String ruleSetId) {
        RuleDocument email = new RuleDocument();
        email.setId("rule_email_domain");
        email.setRuleSetId(ruleSetId);
        email.setCustomerType("BASE");
        email.setName("邮箱域名得分");
        email.setRuleType("ENUM_SCORE_RULE");
        email.setPriority(260);
        email.setEnabled(true);
        email.setField("emailDomain");
        email.setEnumScores(List.of(
                enumScore("gmail.com", 1),
                enumScore("163.com", 2),
                enumScore("qq.com", 2),
                enumScore("__DEFAULT__", 0)));
        email.setRuleCategory("BUSINESS");
        email.setLocked(false);
        email.setConfigVersion(1);
        email.setDescription("按邮箱域名精确匹配得分；业务可增删域名行");
        return email;
    }

    private Map<String, Object> enumScore(String value, int score) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("value", value);
        m.put("score", score);
        return m;
    }

    /** 所有 ENUM_SCORE_RULE 补齐「其他」默认项（幂等，不覆盖已有默认分）。 */
    private void ensureDefaultEnumScores(RuleRepository ruleRepo) {
        for (RuleDocument rule : ruleRepo.findAll()) {
            if (!"ENUM_SCORE_RULE".equals(rule.getRuleType())) {
                continue;
            }
            List<Map<String, Object>> scores = rule.getEnumScores() == null
                    ? new ArrayList<>()
                    : new ArrayList<>(rule.getEnumScores());
            boolean hasDefault = scores.stream()
                    .anyMatch(e -> "__DEFAULT__".equals(String.valueOf(e.get("value"))));
            if (hasDefault) {
                continue;
            }
            scores.add(enumScore("__DEFAULT__", 0));
            rule.setEnumScores(scores);
            ruleRepo.save(rule);
        }
    }

    private List<ClassificationCategoryDocument> loadClassificationCategories() throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        List<ClassificationCategoryDocument> categories = mapper.readValue(
                new ClassPathResource(CLASSIFICATION_RESOURCE).getInputStream(),
                new TypeReference<>() {});
        for (ClassificationCategoryDocument doc : categories) {
            doc.setId(ClassificationCategoryDocument.compositeId(
                    doc.getRatingInputSetCode(), doc.getRatingInputFieldCode()));
        }
        return categories;
    }

    private void syncDerivedRules(List<ClassificationCategoryDocument> categories,
                                  FieldSchemaRepository fieldSchemaRepo,
                                  RuleRepository ruleRepo,
                                  RuleSetRepository ruleSetRepo) {
        if (categories.isEmpty()) {
            throw new IllegalStateException("classification-category 规则列表为空");
        }

        String setCode = categories.get(0).getRatingInputSetCode();
        String baseRuleSetId = "ruleset_" + setCode.toLowerCase() + "_active";

        if (fieldSchemaRepo.count() == 0) {
            fieldSchemaRepo.saveAll(ClassificationCategoryRuleAdapter.toFieldSchemas(categories));
        }
        if (ruleRepo.count() == 0) {
            List<RuleDocument> rules = ClassificationCategoryRuleAdapter.toRules(categories, baseRuleSetId);
            for (RuleDocument rule : rules) {
                rule.setConfigVersion(1);
            }
            ruleRepo.saveAll(rules);
        }

        List<String> baseRuleIds = ruleRepo.findAll().stream()
                .filter(rule -> baseRuleSetId.equals(rule.getRuleSetId()))
                .map(RuleDocument::getId)
                .toList();

        RuleSetDocument baseRuleSet = ClassificationCategoryRuleAdapter.toRuleSet(setCode, baseRuleIds);
        ruleSetRepo.save(baseRuleSet);
        // BR-009：不再种子零售/私行规则分轨；评分一律使用 BASE 统一规则集
    }

    private Map<String, RiskLevelConfigDocument> seedRiskLevelConfigs(RiskLevelConfigRepository repo)
            throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        List<Map<String, Object>> rows = mapper.readValue(
                new ClassPathResource(GRADE_LEVELS_RESOURCE).getInputStream(),
                new TypeReference<>() {});
        List<RiskLevelConfigDocument> docs = rows.stream().map(this::toGradeDocument).toList();
        repo.saveAll(docs);
        return indexGrades(docs);
    }

    private Map<String, RiskLevelConfigDocument> indexGrades(List<RiskLevelConfigDocument> docs) {
        Map<String, RiskLevelConfigDocument> map = new LinkedHashMap<>();
        for (RiskLevelConfigDocument doc : docs) {
            map.put(doc.getRiskLevel(), doc);
        }
        return map;
    }

    private RiskLevelConfigDocument toGradeDocument(Map<String, Object> row) {
        RiskLevelConfigDocument doc = new RiskLevelConfigDocument();
        doc.setRiskLevel(String.valueOf(row.get("gradeCode")));
        doc.setDisplayName(String.valueOf(row.get("displayNameChinese")));
        Object en = row.get("displayNameEnglish");
        doc.setDisplayNameEnglish(en != null ? String.valueOf(en) : null);
        doc.setDescription(row.get("description") != null ? String.valueOf(row.get("description")) : "");
        doc.setDailyNonCounterLimit(toLong(row.get("dailyNonCounterLimit")));
        doc.setSingleTransactionLimit(toLong(row.get("singleTransactionLimit")));
        long dailyTransfer = row.get("dailyTransferLimit") != null
                ? toLong(row.get("dailyTransferLimit"))
                : doc.getDailyNonCounterLimit();
        doc.setDailyTransferLimit(dailyTransfer);
        doc.setSortOrder(row.get("sortOrder") instanceof Number n ? n.intValue() : 0);
        doc.setRegulatoryLocked(row.get("regulatoryLocked") instanceof Boolean b && b);
        return doc;
    }

    private long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return value == null ? 0L : Long.parseLong(value.toString());
    }

    private long limitOf(Map<String, RiskLevelConfigDocument> grades, String code) {
        RiskLevelConfigDocument grade = grades.get(code);
        if (grade == null) {
            throw new IllegalStateException("score_mappings 引用了不存在的等级: " + code);
        }
        return grade.getDailyNonCounterLimit();
    }

    private void seedScoreMappings(ScoreMappingRepository repo,
                                   Map<String, RiskLevelConfigDocument> grades) {
        // BR-009：同分段零售/私行可映射不同等级（例：10–20 分）
        List<Map<String, Object>> retailBands = List.of(
                band(0, 9, "R3_HIGH", limitOf(grades, "R3_HIGH")),
                band(10, 20, "R2_MEDIUM", limitOf(grades, "R2_MEDIUM")),
                band(21, 999, "R1_LOW", limitOf(grades, "R1_LOW")));
        List<Map<String, Object>> privateBands = List.of(
                band(0, 9, "R2_MEDIUM", limitOf(grades, "R2_MEDIUM")),
                band(10, 20, "R1_LOW", limitOf(grades, "R1_LOW")),
                band(21, 999, "R1_LOW", limitOf(grades, "R1_LOW")));
        repo.saveAll(List.of(
                scoreMapping("BASE", "score_mapping_base_active", retailBands),
                scoreMapping("RETAIL", "score_mapping_retail_active", retailBands),
                scoreMapping("PRIVATE", "score_mapping_private_active", privateBands)));
    }

    private ScoreMappingDocument scoreMapping(String type, String id, List<Map<String, Object>> bands) {
        ScoreMappingDocument doc = new ScoreMappingDocument();
        doc.setId(id);
        doc.setCustomerType(type);
        doc.setStatus("ACTIVE");
        doc.setDefaultRiskLevel("R2_MEDIUM");
        doc.setMappings(bands);
        return doc;
    }

    private Map<String, Object> band(int min, int max, String level, long limit) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("minScore", min);
        m.put("maxScore", max);
        m.put("riskLevel", level);
        m.put("transferLimit", limit);
        return m;
    }
}
