package com.bank.rating.persistence.repository;

import com.bank.rating.persistence.model.RiskLevelConfigDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface RiskLevelConfigRepository extends MongoRepository<RiskLevelConfigDocument, String> {

    List<RiskLevelConfigDocument> findAllByOrderBySortOrderAsc();
}
