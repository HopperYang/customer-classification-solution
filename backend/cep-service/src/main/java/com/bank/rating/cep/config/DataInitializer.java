package com.bank.rating.cep.config;

import com.bank.rating.cep.model.*;
import com.bank.rating.cep.repository.*;
import com.bank.rating.cep.support.ClassificationCategoryRuleAdapter;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.*;

/**
 * 从 classification-category.json 加载规则定义，并同步生成引擎所需的 FieldSchema / Rule / RuleSet。
 * 重置数据：docker compose down -v && docker compose up -d mongodb，然后重启 cep-service
 */
@Configuration
public class DataInitializer {

    private static final String CLASSIFICATION_RESOURCE = "classification-category.json";

    @Bean
    CommandLineRunner seed(
            ClassificationCategoryRepository categoryRepo,
            FieldSchemaRepository fieldSchemaRepo,
            RuleSetRepository ruleSetRepo,
            RuleRepository ruleRepo,
            ScoreMappingRepository scoreMappingRepo,
            RiskLevelConfigRepository riskLevelConfigRepo) {
        return args -> {
            if (ruleSetRepo.count() > 0) {
                return;
            }

            if (riskLevelConfigRepo.count() == 0) {
                seedRiskLevelConfigs(riskLevelConfigRepo);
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
                seedScoreMappings(scoreMappingRepo);
            }
        };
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
            ruleRepo.saveAll(rules);
        }

        List<String> baseRuleIds = ruleRepo.findAll().stream()
                .filter(rule -> baseRuleSetId.equals(rule.getRuleSetId()))
                .map(RuleDocument::getId)
                .toList();

        RuleSetDocument baseRuleSet = ClassificationCategoryRuleAdapter.toRuleSet(setCode, baseRuleIds);
        ruleSetRepo.save(baseRuleSet);
        ruleSetRepo.saveAll(List.of(
                childRuleSet("ruleset_retail_active", "RETAIL", baseRuleSetId, List.of()),
                childRuleSet("ruleset_private_active", "PRIVATE", baseRuleSetId, List.of())));
    }

    private RuleSetDocument childRuleSet(String id, String customerType, String baseRuleSetId,
                                       List<String> ruleIds) {
        RuleSetDocument ruleSet = new RuleSetDocument();
        ruleSet.setId(id);
        ruleSet.setCustomerType(customerType);
        ruleSet.setBaseRuleSetId(baseRuleSetId);
        ruleSet.setVersion(1);
        ruleSet.setStatus("ACTIVE");
        ruleSet.setRuleIds(ruleIds);
        return ruleSet;
    }

    private void seedRiskLevelConfigs(RiskLevelConfigRepository repo) {
        repo.saveAll(List.of(
                riskLevel("R5_PROHIBITED", "禁止类 (R5)", "命中监管黑名单/制裁/司法冻结",
                        0, 0, 5, true),
                riskLevel("R4_VERY_HIGH", "极高风险 (R4)", "PEP、高风险国家、严重违法失信",
                        5_000, 5_000, 4, true),
                riskLevel("R3_HIGH", "高风险 (R3)", "综合评分较高",
                        20_000, 20_000, 3, true),
                riskLevel("R2_MEDIUM", "中风险 (R2)", "普通客户默认区间",
                        100_000, 50_000, 2, false),
                riskLevel("R1_LOW", "低风险 (R1)", "优质客户",
                        500_000, 200_000, 1, false)));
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

    private void seedScoreMappings(ScoreMappingRepository repo) {
        repo.saveAll(List.of(
                scoreMapping("BASE", "score_mapping_base_active", List.of(
                        band(0, 5, "R3_HIGH", 20_000),
                        band(6, 12, "R2_MEDIUM", 100_000),
                        band(13, 999, "R1_LOW", 500_000))),
                scoreMapping("RETAIL", "score_mapping_retail_active", List.of(
                        band(0, 5, "R3_HIGH", 20_000),
                        band(6, 12, "R2_MEDIUM", 100_000),
                        band(13, 999, "R1_LOW", 500_000))),
                scoreMapping("PRIVATE", "score_mapping_private_active", List.of(
                        band(0, 8, "R2_MEDIUM", 100_000),
                        band(9, 999, "R1_LOW", 500_000)))));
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
