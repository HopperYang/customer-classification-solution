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
            if (cityRepo.count() == 0) {
                try {
                    seedCities(cityRepo);
                } catch (IOException ex) {
                    throw new IllegalStateException("无法加载 cities-seed.json", ex);
                }
            }
            if (branchRepo.count() == 0) {
                seedBranches(branchRepo);
            }
            ensureExtraFieldSchemas(fieldSchemaRepo);
            if (ruleSetRepo.count() > 0) {
                ensureExtraBusinessRules(ruleRepo, ruleSetRepo);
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
        };
    }

    private void ensureExtraFieldSchemas(FieldSchemaRepository fieldSchemaRepo) {
        saveSchemaIfAbsent(fieldSchemaRepo, "idCardNumber", "身份证号码", "STRING",
                List.of("EQ", "CONTAINS"));
        saveSchemaIfAbsent(fieldSchemaRepo, "accountOpenCity", "开户城市码", "STRING",
                List.of("EQ", "IN", "NE"));
        saveSchemaIfAbsent(fieldSchemaRepo, "email", "电子邮箱", "STRING",
                List.of("EQ", "CONTAINS"));
        saveSchemaIfAbsent(fieldSchemaRepo, "isRemoteAccountOpening", "是否异地开户", "BOOLEAN",
                List.of("EQ"));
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

    private void seedCities(CityRepository cityRepo) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        List<CityDocument> cities = mapper.readValue(
                new ClassPathResource("cities-seed.json").getInputStream(),
                new TypeReference<>() {});
        cityRepo.saveAll(cities);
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
                    Map.of("value", "false", "score", 8)));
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
            RuleDocument email = new RuleDocument();
            email.setId("rule_email_domain");
            email.setRuleSetId(ruleSetId);
            email.setCustomerType("BASE");
            email.setName("邮箱域名得分");
            email.setRuleType("SCORE_RULE");
            email.setPriority(260);
            email.setEnabled(true);
            email.setCondition(Map.of(
                    "type", "COMPARE",
                    "field", "email",
                    "operator", "CONTAINS",
                    "value", "gmail.com"));
            email.setAction(Map.of("type", "ADD_SCORE", "score", 2));
            email.setRuleCategory("BUSINESS");
            email.setLocked(false);
            email.setConfigVersion(1);
            email.setDescription("邮箱包含 gmail.com 加分");
            ruleRepo.save(email);
            ids.add(email.getId());
        }

        base.setRuleIds(ids);
        ruleSetRepo.save(base);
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
