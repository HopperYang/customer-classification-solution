package com.bank.rating.api;

import com.bank.rating.domain.*;
import com.bank.rating.service.MetadataService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/metadata")
public class MetadataController {

    private final MetadataService metadataService;

    public MetadataController(MetadataService metadataService) {
        this.metadataService = metadataService;
    }

    @GetMapping("/cities")
    public List<City> cities(@RequestParam(required = false) String q) {
        return metadataService.listCities(q);
    }

    @PutMapping("/cities/{cityCode}")
    public City saveCity(@PathVariable String cityCode, @RequestBody City city) {
        return metadataService.saveCity(new City(
                cityCode, city.cityName(), city.provinceCode(), city.provinceName()));
    }

    @DeleteMapping("/cities/{cityCode}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCity(@PathVariable String cityCode) {
        metadataService.deleteCity(cityCode);
    }

    @GetMapping("/branches")
    public List<Branch> branches(@RequestParam(required = false) String q) {
        return metadataService.listBranches(q);
    }

    @PutMapping("/branches/{mscode}")
    public Branch saveBranch(@PathVariable String mscode, @RequestBody Branch branch) {
        return metadataService.saveBranch(new Branch(
                mscode, branch.branchName(), branch.cityCode(), branch.address(), branch.businessHours()));
    }

    @DeleteMapping("/branches/{mscode}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteBranch(@PathVariable String mscode) {
        metadataService.deleteBranch(mscode);
    }

    @GetMapping("/occupations")
    public FieldSchema occupations() {
        return metadataService.getOccupationSchema();
    }

    @PutMapping("/occupations")
    public FieldSchema saveOccupations(@RequestBody FieldSchema schema) {
        return metadataService.saveOccupationSchema(schema);
    }

    @GetMapping("/score-mappings")
    public List<ScoreMapping> scoreMappings() {
        return metadataService.listScoreMappings();
    }

    @PutMapping("/score-mappings/{id}")
    public ScoreMapping saveScoreMapping(@PathVariable String id, @RequestBody ScoreMapping mapping) {
        return metadataService.saveScoreMapping(new ScoreMapping(
                id, mapping.customerType(), mapping.mappings(), mapping.defaultRiskLevel()));
    }

    @GetMapping("/risk-levels")
    public List<RiskLevelConfig> riskLevels() {
        return metadataService.listRiskLevels();
    }

    @PutMapping("/risk-levels/{code}")
    public RiskLevelConfig saveRiskLevel(@PathVariable String code, @RequestBody RiskLevelConfig config) {
        return metadataService.saveRiskLevel(new RiskLevelConfig(
                code,
                config.displayName(),
                config.displayNameEnglish(),
                config.description(),
                config.dailyNonCounterLimit(),
                config.singleTransactionLimit(),
                config.dailyTransferLimit(),
                config.sortOrder(),
                config.regulatoryLocked()));
    }
}
