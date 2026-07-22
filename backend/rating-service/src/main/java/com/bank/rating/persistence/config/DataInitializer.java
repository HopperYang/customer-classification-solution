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
 * 从 classification-category.json 加载规则定义，并同步生成引擎所需的 FieldSchema / Rule / RuleSet。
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
            RiskLevelConfigRepository riskLevelConfigRepo) {
        return args -> {
            if (ruleSetRepo.count() > 0) {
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
        repo.saveAll(List.of(
                scoreMapping("BASE", "score_mapping_base_active", List.of(
                        band(0, 5, "R3_HIGH", limitOf(grades, "R3_HIGH")),
                        band(6, 12, "R2_MEDIUM", limitOf(grades, "R2_MEDIUM")),
                        band(13, 999, "R1_LOW", limitOf(grades, "R1_LOW")))),
                scoreMapping("RETAIL", "score_mapping_retail_active", List.of(
                        band(0, 5, "R3_HIGH", limitOf(grades, "R3_HIGH")),
                        band(6, 12, "R2_MEDIUM", limitOf(grades, "R2_MEDIUM")),
                        band(13, 999, "R1_LOW", limitOf(grades, "R1_LOW")))),
                scoreMapping("PRIVATE", "score_mapping_private_active", List.of(
                        band(0, 8, "R2_MEDIUM", limitOf(grades, "R2_MEDIUM")),
                        band(9, 999, "R1_LOW", limitOf(grades, "R1_LOW"))))));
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
