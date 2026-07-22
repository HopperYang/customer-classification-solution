package com.bank.rating.service;

import com.bank.rating.domain.*;
import com.bank.rating.persistence.StrategyStore;
import com.bank.rating.persistence.model.BranchDocument;
import com.bank.rating.persistence.model.CityDocument;
import com.bank.rating.persistence.repository.BranchRepository;
import com.bank.rating.persistence.repository.CityRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class MetadataService {

    public static final String OCCUPATION_FIELD = "jobTitle";

    private final CityRepository cityRepository;
    private final BranchRepository branchRepository;
    private final StrategyStore strategyStore;
    private final FieldSchemaManagementService fieldSchemaManagementService;

    public MetadataService(CityRepository cityRepository,
                           BranchRepository branchRepository,
                           StrategyStore strategyStore,
                           FieldSchemaManagementService fieldSchemaManagementService) {
        this.cityRepository = cityRepository;
        this.branchRepository = branchRepository;
        this.strategyStore = strategyStore;
        this.fieldSchemaManagementService = fieldSchemaManagementService;
    }

    public List<City> listCities(String q) {
        List<CityDocument> docs;
        if (q == null || q.isBlank()) {
            docs = cityRepository.findAll();
        } else if (q.chars().allMatch(Character::isDigit)) {
            docs = cityRepository.findByCityCodeStartingWith(q.trim());
        } else {
            docs = cityRepository.findByCityNameContainingIgnoreCase(q.trim());
        }
        return docs.stream().map(this::toCity).toList();
    }

    public City saveCity(City city) {
        CityDocument doc = new CityDocument();
        doc.setCityCode(city.cityCode());
        doc.setCityName(city.cityName());
        doc.setProvinceCode(city.provinceCode());
        doc.setProvinceName(city.provinceName());
        return toCity(cityRepository.save(doc));
    }

    public void deleteCity(String cityCode) {
        cityRepository.deleteById(cityCode);
    }

    public List<Branch> listBranches(String q) {
        List<BranchDocument> docs;
        if (q == null || q.isBlank()) {
            docs = branchRepository.findAll();
        } else if (q.chars().allMatch(Character::isDigit) && q.length() <= 4) {
            docs = branchRepository.findByCityCode(q.trim());
        } else {
            docs = branchRepository.findByBranchNameContainingIgnoreCase(q.trim());
        }
        return docs.stream().map(this::toBranch).toList();
    }

    public Branch saveBranch(Branch branch) {
        BranchDocument doc = new BranchDocument();
        doc.setMscode(branch.mscode());
        doc.setBranchName(branch.branchName());
        doc.setCityCode(branch.cityCode());
        doc.setAddress(branch.address());
        doc.setBusinessHours(branch.businessHours());
        return toBranch(branchRepository.save(doc));
    }

    public void deleteBranch(String mscode) {
        branchRepository.deleteById(mscode);
    }

    public FieldSchema getOccupationSchema() {
        return strategyStore.getFieldSchemas().stream()
                .filter(s -> OCCUPATION_FIELD.equals(s.fieldKey()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("职业字段不存在: " + OCCUPATION_FIELD));
    }

    public FieldSchema saveOccupationSchema(FieldSchema schema) {
        FieldSchema fixed = new FieldSchema(
                OCCUPATION_FIELD,
                schema.displayName(),
                schema.dataType(),
                schema.operators(),
                schema.enumValues(),
                schema.enumItems(),
                schema.valueSource());
        return fieldSchemaManagementService.updateFieldSchema(OCCUPATION_FIELD, fixed);
    }

    public List<ScoreMapping> listScoreMappings() {
        return strategyStore.listScoreMappings();
    }

    public ScoreMapping saveScoreMapping(ScoreMapping mapping) {
        return strategyStore.saveScoreMapping(mapping);
    }

    public List<RiskLevelConfig> listRiskLevels() {
        return strategyStore.getRiskLevelConfigs();
    }

    public RiskLevelConfig saveRiskLevel(RiskLevelConfig config) {
        return strategyStore.saveRiskLevelConfig(config);
    }

    private City toCity(CityDocument doc) {
        return new City(doc.getCityCode(), doc.getCityName(), doc.getProvinceCode(), doc.getProvinceName());
    }

    private Branch toBranch(BranchDocument doc) {
        return new Branch(doc.getMscode(), doc.getBranchName(), doc.getCityCode(),
                doc.getAddress(), doc.getBusinessHours());
    }
}
