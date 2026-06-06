package com.bank.rating.cep.config;

import com.bank.rating.cep.model.*;
import com.bank.rating.cep.repository.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.*;

/**
 * Mock 种子数据 v3：监管规则 + 业务规则 + 行业常见规则 + 风险等级非柜面额度表。
 * 重置数据：docker compose down -v && docker compose up -d mongodb
 */
@Configuration
public class DataInitializer {

    @Bean
    CommandLineRunner seed(
            FieldSchemaRepository fieldSchemaRepo,
            RuleSetRepository ruleSetRepo,
            RuleRepository ruleRepo,
            ScoreMappingRepository scoreMappingRepo,
            RiskLevelConfigRepository riskLevelConfigRepo) {
        return args -> {
            if (fieldSchemaRepo.count() > 0) {
                return;
            }
            seedRiskLevelConfigs(riskLevelConfigRepo);
            seedFieldSchemas(fieldSchemaRepo);
            List<String> baseRuleIds = seedBaseRules(ruleRepo);
            seedBaseRuleSet(ruleSetRepo, baseRuleIds);
            seedRetailRules(ruleSetRepo, ruleRepo);
            seedPrivateRules(ruleSetRepo, ruleRepo);
            seedScoreMappings(scoreMappingRepo);
        };
    }

    // ── 风险等级与非柜面转账额度上限表（监管锁定） ─────────────────────────

    private void seedRiskLevelConfigs(RiskLevelConfigRepository repo) {
        repo.saveAll(List.of(
                riskLevel("R5_PROHIBITED", "禁止类 (R5)", "命中监管黑名单/制裁/司法冻结",
                        0, 0, 5, true),
                riskLevel("R4_VERY_HIGH", "极高风险 (R4)", "PEP、高风险国家、严重违法失信",
                        5_000, 5_000, 4, true),
                riskLevel("R3_HIGH", "高风险 (R3)", "综合评分较高或未成年人限制",
                        20_000, 20_000, 3, true),
                riskLevel("R2_MEDIUM", "中风险 (R2)", "普通零售客户默认区间",
                        100_000, 50_000, 2, false),
                riskLevel("R1_LOW", "低风险 (R1)", "优质客户：高收入、稳定职业、完整KYC",
                        500_000, 200_000, 1, false),
                riskLevel("PRIVATE_VIP", "私行尊享", "私人银行高净值客户专属额度",
                        2_000_000, 1_000_000, 0, false)));
    }

    private RiskLevelConfigDocument riskLevel(String code, String name, String desc,
                                              long daily, long single, int order, boolean locked) {
        RiskLevelConfigDocument doc = new RiskLevelConfigDocument();
        doc.setRiskLevel(code);
        doc.setDisplayName(name);
        doc.setDescription(desc);
        doc.setDailyNonCounterLimit(daily);
        doc.setSingleTransactionLimit(single);
        doc.setSortOrder(order);
        doc.setRegulatoryLocked(locked);
        return doc;
    }

    // ── 字段元数据 ────────────────────────────────────────────────────────

    private void seedFieldSchemas(FieldSchemaRepository repo) {
        repo.saveAll(List.of(
                schema("gender", "性别", "ENUM", List.of("EQ", "IN"), List.of("MALE", "FEMALE", "OTHER"),
                        "核心客户信息系统 (CIF)"),
                schema("age", "年龄", "NUMBER", List.of("EQ", "GT", "GTE", "LT", "LTE", "BETWEEN"), null,
                        "核心客户信息系统 · 身份证件 OCR"),
                schema("annualIncome", "年收入(元)", "NUMBER", List.of("GT", "GTE", "LT", "LTE", "BETWEEN"), null,
                        "信贷系统 · 客户收入申报"),
                schema("jobTitle", "职务", "ENUM", List.of("EQ", "IN"),
                        List.of("GENERAL_MANAGER", "DIRECTOR", "SENIOR_MANAGER", "EMPLOYEE", "SELF_EMPLOYED", "STUDENT", "RETIRED", "OTHER"),
                        "CRM 客户档案"),
                schema("companySize", "公司规模", "ENUM", List.of("EQ", "IN"),
                        List.of("MICRO", "SMALL", "MEDIUM", "LARGE", "ENTERPRISE"),
                        "CRM 客户档案 · 企查查"),
                schema("regionCode", "所在地区", "ENUM", List.of("EQ", "IN"),
                        List.of("SH", "BJ", "GZ", "SZ", "OTHER"),
                        "核心客户信息系统 · 联系地址"),
                schema("accountAgeYears", "开户年限", "NUMBER", List.of("GT", "GTE", "LT", "LTE"), null,
                        "核心账务系统"),
                schema("kycLevel", "KYC等级", "ENUM", List.of("EQ", "IN"), List.of("BASIC", "STANDARD", "ENHANCED"),
                        "AML/KYC 尽调系统"),
                schema("isRegulatoryBlacklist", "监管黑名单", "BOOLEAN", List.of("EQ"), null,
                        "反洗钱名单系统"),
                schema("isSanctionList", "制裁名单", "BOOLEAN", List.of("EQ"), null,
                        "CEP 制裁名单服务"),
                schema("isJudicialFreeze", "司法冻结", "BOOLEAN", List.of("EQ"), null,
                        "司法查控系统"),
                schema("isPep", "政治公众人物(PEP)", "BOOLEAN", List.of("EQ"), null,
                        "PEP 筛查系统"),
                schema("isSeriousViolation", "严重违法失信", "BOOLEAN", List.of("EQ"), null,
                        "国家企业信用信息公示系统"),
                schema("nationalityRisk", "国籍风险", "ENUM", List.of("EQ", "IN"),
                        List.of("LOW", "MEDIUM", "HIGH", "PROHIBITED"),
                        "CEP 国籍风险清单"),
                schema("blacklistRegions", "地区监管名单", "ENUM", List.of("CONTAINS", "IN"),
                        List.of("SH_REGULATORY", "BJ_REGULATORY", "FATF_GREY", "FATF_BLACK"),
                        "CEP 外部名单服务"),
                schema("privateAum", "管理资产(私行,万元)", "NUMBER", List.of("GT", "GTE"), null,
                        "私人银行 AUM 系统"),
                schema("industryCode", "行业类别", "ENUM", List.of("EQ", "IN"),
                        List.of("PUBLIC_SECTOR", "FINANCE", "IT", "MANUFACTURING", "REAL_ESTATE",
                                "RETAIL_SERVICE", "CASH_INTENSIVE", "GAMBLING_CRYPTO", "OTHER"),
                        "工商登记 · 行业分类系统"),
                schema("creditOverdueCount", "征信逾期次数", "NUMBER", List.of("EQ", "GT", "GTE", "LT", "LTE"), null,
                        "人民银行征信系统"),
                schema("monthlyNonCounterTxCount", "月非柜面交易笔数", "NUMBER", List.of("GT", "GTE", "LT", "LTE", "BETWEEN"), null,
                        "反洗钱监测系统"),
                schema("isSalaryAccount", "代发工资户", "BOOLEAN", List.of("EQ"), null,
                        "核心账务系统 · 代发签约"),
                schema("kycExpiredDays", "KYC过期天数", "NUMBER", List.of("GT", "GTE", "EQ"), null,
                        "AML/KYC 尽调系统"),
                schema("hasAbnormalTransaction", "异常交易标识", "BOOLEAN", List.of("EQ"), null,
                        "反洗钱监测系统")));
    }

    private FieldSchemaDocument schema(String key, String name, String type,
                                       List<String> ops, List<String> enums, String valueSource) {
        FieldSchemaDocument doc = new FieldSchemaDocument();
        doc.setFieldKey(key);
        doc.setDisplayName(name);
        doc.setDataType(type);
        doc.setOperators(ops);
        doc.setEnumValues(enums);
        doc.setValueSource(valueSource);
        return doc;
    }

    // ── BASE 规则：监管(锁定) + 业务(可编辑) ──────────────────────────────

    private List<String> seedBaseRules(RuleRepository ruleRepo) {
        List<RuleDocument> rules = new ArrayList<>();

        // 监管规则 priority 1-10，不可修改
        rules.add(regulatoryBlacklist("rule_reg_blacklist", 1,
                "监管/公安黑名单",
                "命中监管黑名单客户，强制禁止类，非柜面额度为零",
                "《反洗钱法》第三十二条",
                or(compare("isRegulatoryBlacklist", "EQ", true),
                        compare("blacklistRegions", "CONTAINS", "SH_REGULATORY"),
                        compare("blacklistRegions", "CONTAINS", "FATF_BLACK")),
                forceLevel("R5_PROHIBITED", 0)));

        rules.add(regulatoryBlacklist("rule_reg_sanction", 2,
                "国际制裁名单",
                "命中 UN/OFAC 等制裁名单",
                "中国人民银行反洗钱局通知",
                compare("isSanctionList", "EQ", true),
                forceLevel("R5_PROHIBITED", 0)));

        rules.add(regulatoryBlacklist("rule_reg_judicial", 3,
                "司法冻结账户",
                "账户处于司法冻结/受控状态",
                "《民事诉讼法》相关司法解释",
                compare("isJudicialFreeze", "EQ", true),
                forceLevel("R5_PROHIBITED", 0)));

        rules.add(regulatoryBlacklist("rule_reg_serious_violation", 4,
                "严重违法失信",
                "国家企业信用信息公示系统严重违法失信",
                "发改委《关于对违法失信当事人实施联合惩戒的意见》",
                compare("isSeriousViolation", "EQ", true),
                forceLevel("R4_VERY_HIGH", 5_000)));

        rules.add(regulatoryBlacklist("rule_reg_pep", 5,
                "政治公众人物(PEP)",
                "PEP 客户需强化尽调，限制非柜面额度",
                "银监办发〔2017〕94号 受益所有人识别",
                compare("isPep", "EQ", true),
                forceLevel("R4_VERY_HIGH", 5_000)));

        rules.add(regulatoryBlacklist("rule_reg_minor", 6,
                "未成年人非柜面限制",
                "未满18周岁客户限制非柜面转账",
                "未成年人银行账户管理相关规定",
                compare("age", "LT", 18),
                forceLevel("R3_HIGH", 20_000)));

        rules.add(regulatoryBlacklist("rule_reg_high_risk_country", 7,
                "禁止类国籍/地区",
                "FATF 黑名单国家或地区",
                "FATF 高风险国家/地区清单",
                compare("nationalityRisk", "EQ", "PROHIBITED"),
                forceLevel("R5_PROHIBITED", 0)));

        // 业务规则 priority 100+，可编辑
        rules.add(businessThreshold("rule_age_base", 100, "年龄分段评分",
                "根据年龄段评估客户生命周期风险", "age",
                List.of(segment(0, 18, 8), segment(18, 22, 12), segment(22, 35, 18),
                        segment(35, 50, 15), segment(50, 60, 10), segment(60, null, 6))));

        rules.add(businessThreshold("rule_income_base", 110, "年收入分段评分",
                "收入水平反映还款与交易能力", "annualIncome",
                List.of(segment(0, 50_000, 5), segment(50_000, 150_000, 10),
                        segment(150_000, 300_000, 15), segment(300_000, 800_000, 20),
                        segment(800_000, null, 25))));

        rules.add(businessScore("rule_job_base", 120, "职业类型评分",
                "职业稳定性与风险关联",
                in("jobTitle", List.of("GENERAL_MANAGER", "DIRECTOR", "SENIOR_MANAGER")),
                12));

        rules.add(businessScore("rule_job_risk", 121, "高风险职业扣分",
                "自由职业、学生等波动较大职业",
                in("jobTitle", List.of("SELF_EMPLOYED", "STUDENT")),
                -5));

        rules.add(businessEnumScore("rule_company_size", 130, "雇主规模评分",
                "按雇主/公司规模给予不同得分", "companySize",
                List.of(
                        enumScore("MICRO", 3),
                        enumScore("SMALL", 6),
                        enumScore("MEDIUM", 10),
                        enumScore("LARGE", 14),
                        enumScore("ENTERPRISE", 16))));

        rules.add(businessThreshold("rule_account_tenure", 140, "开户年限评分",
                "老客户行为更可预测", "accountAgeYears",
                List.of(segment(0, 1, 3), segment(1, 3, 8), segment(3, 5, 12),
                        segment(5, null, 15))));

        rules.add(businessScore("rule_kyc_enhanced", 150, "增强KYC加分",
                "完成增强型尽职调查",
                compare("kycLevel", "EQ", "ENHANCED"), 10));

        rules.add(businessScore("rule_kyc_basic_penalty", 151, "基础KYC扣分",
                "KYC 信息不完整",
                compare("kycLevel", "EQ", "BASIC"), -8));

        rules.add(businessScore("rule_region_medium", 160, "中等风险地区",
                "业务可配置的地区风险调整",
                in("regionCode", List.of("GZ", "OTHER")), -3));

        rules.add(businessEnumScore("rule_industry_risk", 165, "行业风险评分",
                "不同行业洗钱/欺诈风险差异", "industryCode",
                List.of(
                        enumScore("PUBLIC_SECTOR", 10),
                        enumScore("FINANCE", 9),
                        enumScore("IT", 9),
                        enumScore("MANUFACTURING", 7),
                        enumScore("REAL_ESTATE", 5),
                        enumScore("RETAIL_SERVICE", 4),
                        enumScore("OTHER", 3),
                        enumScore("CASH_INTENSIVE", -6),
                        enumScore("GAMBLING_CRYPTO", -12))));

        rules.add(businessThreshold("rule_credit_overdue", 170, "征信逾期评分",
                "征信逾期次数反映信用风险", "creditOverdueCount",
                List.of(segment(0, 1, 6), segment(1, 3, 0), segment(3, null, -15))));

        rules.add(businessScore("rule_salary_account", 171, "代发工资户加分",
                "稳定代发收入客户",
                compare("isSalaryAccount", "EQ", true), 6));

        rules.add(businessScore("rule_nationality_high", 172, "高风险国籍扣分",
                "FATF 灰名单等较高风险国籍",
                compare("nationalityRisk", "EQ", "HIGH"), -8));

        rules.add(businessScore("rule_kyc_expired", 173, "KYC过期扣分",
                "尽职调查信息过期需更新",
                compare("kycExpiredDays", "GT", 0), -10));

        rules.add(businessScore("rule_abnormal_tx", 174, "异常交易扣分",
                "近90天触发异常交易监测",
                compare("hasAbnormalTransaction", "EQ", true), -12));

        rules.add(businessScore("rule_income_job_mismatch", 175, "收入职业不匹配",
                "学生/自由职业申报过高收入",
                and(in("jobTitle", List.of("SELF_EMPLOYED", "STUDENT")),
                        compare("annualIncome", "GT", 500_000)),
                -10));

        rules.add(businessThreshold("rule_monthly_tx", 176, "非柜面交易活跃度",
                "交易笔数过高或过低均需关注", "monthlyNonCounterTxCount",
                List.of(segment(0, 5, 2), segment(5, 30, 6), segment(30, 100, 4),
                        segment(100, null, -4))));

        ruleRepo.saveAll(rules);
        return rules.stream().map(RuleDocument::getId).toList();
    }

    private void seedBaseRuleSet(RuleSetRepository ruleSetRepo, List<String> ruleIds) {
        RuleSetDocument baseSet = new RuleSetDocument();
        baseSet.setId("ruleset_base_active");
        baseSet.setCustomerType("BASE");
        baseSet.setVersion(3);
        baseSet.setStatus("ACTIVE");
        baseSet.setRuleIds(ruleIds);
        ruleSetRepo.save(baseSet);
    }

    // ── RETAIL 覆盖/追加 ──────────────────────────────────────────────────

    private void seedRetailRules(RuleSetRepository ruleSetRepo, RuleRepository ruleRepo) {
        RuleDocument ageOverride = businessThresholdOverride(
                "rule_age_retail_override", "ruleset_retail_active", "RETAIL",
                "rule_age_base", 100, "年龄分段(零售加强)",
                "零售渠道年轻客群风险上浮", "age",
                List.of(segment(0, 18, 10), segment(18, 22, 14), segment(22, 35, 20),
                        segment(35, 50, 16), segment(50, 60, 11), segment(60, null, 7)));

        RuleDocument comboRule = businessScoreAppend(
                "rule_age_job_retail", "ruleset_retail_active", "RETAIL",
                200, "高净值管理组合加分",
                "年龄25-55且管理层职务",
                and(compare("age", "GTE", 25), compare("age", "LT", 55),
                        in("jobTitle", List.of("GENERAL_MANAGER", "DIRECTOR", "SENIOR_MANAGER"))),
                15);

        RuleDocument youngManagerRule = businessScoreAppend(
                "rule_young_manager_retail", "ruleset_retail_active", "RETAIL",
                205, "年轻管理层加分",
                "年龄35岁以下且担任管理职务",
                and(compare("age", "LT", 35),
                        in("jobTitle", List.of("GENERAL_MANAGER", "SENIOR_MANAGER", "DIRECTOR"))),
                5);

        ruleRepo.saveAll(List.of(ageOverride, comboRule, youngManagerRule));

        RuleSetDocument retailSet = new RuleSetDocument();
        retailSet.setId("ruleset_retail_active");
        retailSet.setCustomerType("RETAIL");
        retailSet.setBaseRuleSetId("ruleset_base_active");
        retailSet.setVersion(3);
        retailSet.setStatus("ACTIVE");
        retailSet.setRuleIds(List.of(ageOverride.getId(), comboRule.getId(), youngManagerRule.getId()));
        ruleSetRepo.save(retailSet);
    }

    // ── PRIVATE 私行追加 ──────────────────────────────────────────────────

    private void seedPrivateRules(RuleSetRepository ruleSetRepo, RuleRepository ruleRepo) {
        RuleDocument aumRule = businessThresholdAppend(
                "rule_private_aum", "ruleset_private_active", "PRIVATE",
                105, "私行AUM分层加分",
                "管理资产规模反映客户质量", "privateAum",
                List.of(segment(0, 500, 5), segment(500, 2000, 15),
                        segment(2000, 5000, 25), segment(5000, null, 35)));

        RuleDocument kycBonus = businessScoreAppend(
                "rule_private_kyc", "ruleset_private_active", "PRIVATE",
                155, "私行增强KYC额外加分", "私人银行客户强化尽调",
                compare("kycLevel", "EQ", "ENHANCED"), 8);

        ruleRepo.saveAll(List.of(aumRule, kycBonus));

        RuleSetDocument privateSet = new RuleSetDocument();
        privateSet.setId("ruleset_private_active");
        privateSet.setCustomerType("PRIVATE");
        privateSet.setBaseRuleSetId("ruleset_base_active");
        privateSet.setVersion(3);
        privateSet.setStatus("ACTIVE");
        privateSet.setRuleIds(List.of(aumRule.getId(), kycBonus.getId()));
        ruleSetRepo.save(privateSet);
    }

    // ── 得分 → 风险等级映射 ───────────────────────────────────────────────

    private void seedScoreMappings(ScoreMappingRepository repo) {
        repo.save(retailMapping("BASE", "score_mapping_base_active", List.of(
                band(0, 30, "R3_HIGH", 20_000),
                band(31, 55, "R2_MEDIUM", 100_000),
                band(56, 999, "R1_LOW", 500_000))));

        repo.save(retailMapping("RETAIL", "score_mapping_retail_active", List.of(
                band(0, 25, "R3_HIGH", 20_000),
                band(26, 52, "R2_MEDIUM", 100_000),
                band(53, 999, "R1_LOW", 500_000))));

        repo.save(retailMapping("PRIVATE", "score_mapping_private_active", List.of(
                band(0, 30, "R2_MEDIUM", 100_000),
                band(31, 55, "R1_LOW", 500_000),
                band(56, 80, "PRIVATE_VIP", 2_000_000),
                band(81, 999, "PRIVATE_VIP", 2_000_000))));
    }

    private ScoreMappingDocument retailMapping(String type, String id, List<Map<String, Object>> bands) {
        ScoreMappingDocument doc = new ScoreMappingDocument();
        doc.setId(id);
        doc.setCustomerType(type);
        doc.setStatus("ACTIVE");
        doc.setDefaultRiskLevel("R2_MEDIUM");
        doc.setMappings(bands);
        return doc;
    }

    // ── 规则构建辅助 ──────────────────────────────────────────────────────

    private RuleDocument regulatoryBlacklist(String id, int priority, String name,
                                             String description, String regulationRef,
                                             Map<String, Object> condition,
                                             Map<String, Object> action) {
        RuleDocument rule = baseRule(id, "ruleset_base_active", "BASE", name, "BLACKLIST_RULE", priority);
        rule.setRuleCategory("REGULATORY");
        rule.setLocked(true);
        rule.setDescription(description);
        rule.setRegulationRef(regulationRef);
        rule.setCondition(condition);
        rule.setAction(action);
        return rule;
    }

    private RuleDocument businessThreshold(String id, int priority, String name,
                                           String description, String field,
                                           List<Map<String, Object>> segments) {
        RuleDocument rule = baseRule(id, "ruleset_base_active", "BASE", name, "THRESHOLD_RULE", priority);
        rule.setRuleCategory("BUSINESS");
        rule.setLocked(false);
        rule.setDescription(description);
        rule.setField(field);
        rule.setSegments(segments);
        return rule;
    }

    private RuleDocument businessEnumScore(String id, int priority, String name, String description,
                                             String field, List<Map<String, Object>> enumScores) {
        RuleDocument rule = baseRule(id, "ruleset_base_active", "BASE", name, "ENUM_SCORE_RULE", priority);
        rule.setRuleCategory("BUSINESS");
        rule.setLocked(false);
        rule.setDescription(description);
        rule.setField(field);
        rule.setEnumScores(enumScores);
        return rule;
    }

    private Map<String, Object> enumScore(String value, int score) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("value", value);
        entry.put("score", score);
        return entry;
    }

    private RuleDocument businessScore(String id, int priority, String name, String description,
                                       Map<String, Object> condition, int score) {
        RuleDocument rule = baseRule(id, "ruleset_base_active", "BASE", name, "SCORE_RULE", priority);
        rule.setRuleCategory("BUSINESS");
        rule.setLocked(false);
        rule.setDescription(description);
        rule.setCondition(condition);
        rule.setAction(Map.of("type", "ADD_SCORE", "score", score));
        return rule;
    }

    private RuleDocument businessThresholdOverride(String id, String ruleSetId, String type,
                                                   String baseRuleId, int priority,
                                                   String name, String description, String field,
                                                   List<Map<String, Object>> segments) {
        RuleDocument rule = businessThreshold(id, priority, name, description, field, segments);
        rule.setRuleSetId(ruleSetId);
        rule.setCustomerType(type);
        rule.setInheritanceMode("OVERRIDE");
        rule.setBaseRuleId(baseRuleId);
        return rule;
    }

    private RuleDocument businessScoreAppend(String id, String ruleSetId, String type,
                                             int priority, String name, String description,
                                             Map<String, Object> condition, int score) {
        RuleDocument rule = businessScore(id, priority, name, description, condition, score);
        rule.setRuleSetId(ruleSetId);
        rule.setCustomerType(type);
        rule.setInheritanceMode("APPEND");
        return rule;
    }

    private RuleDocument businessThresholdAppend(String id, String ruleSetId, String type,
                                                 int priority, String name, String description,
                                                 String field, List<Map<String, Object>> segments) {
        RuleDocument rule = businessThreshold(id, priority, name, description, field, segments);
        rule.setRuleSetId(ruleSetId);
        rule.setCustomerType(type);
        rule.setInheritanceMode("APPEND");
        return rule;
    }

    private RuleDocument baseRule(String id, String ruleSetId, String type,
                                  String name, String ruleType, int priority) {
        RuleDocument rule = new RuleDocument();
        rule.setId(id);
        rule.setRuleSetId(ruleSetId);
        rule.setCustomerType(type);
        rule.setName(name);
        rule.setRuleType(ruleType);
        rule.setPriority(priority);
        rule.setEnabled(true);
        return rule;
    }

    private Map<String, Object> forceLevel(String riskLevel, long transferLimit) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "FORCE_RISK_LEVEL");
        action.put("riskLevel", riskLevel);
        action.put("transferLimit", transferLimit);
        action.put("stopFurtherEvaluation", true);
        return action;
    }

    private Map<String, Object> segment(Number min, Number max, int score) {
        Map<String, Object> seg = new LinkedHashMap<>();
        seg.put("min", min);
        seg.put("max", max);
        seg.put("minInclusive", true);
        seg.put("maxInclusive", false);
        seg.put("score", score);
        return seg;
    }

    private Map<String, Object> band(int min, int max, String level, long limit) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("minScore", min);
        m.put("maxScore", max);
        m.put("riskLevel", level);
        m.put("transferLimit", limit);
        return m;
    }

    private Map<String, Object> compare(String field, String operator, Object value) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("type", "COMPARE");
        node.put("field", field);
        node.put("operator", operator);
        node.put("value", value);
        return node;
    }

    private Map<String, Object> and(Map<String, Object>... children) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("type", "AND");
        node.put("children", List.of(children));
        return node;
    }

    private Map<String, Object> or(Map<String, Object>... children) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("type", "OR");
        node.put("children", List.of(children));
        return node;
    }

    private Map<String, Object> in(String field, List<?> values) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("type", "COMPARE");
        node.put("field", field);
        node.put("operator", "IN");
        node.put("value", values);
        return node;
    }
}
