package com.bank.rating.cep.repository;

import com.bank.rating.cep.model.RiskLevelConfigDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface RiskLevelConfigRepository extends MongoRepository<RiskLevelConfigDocument, String> {

    List<RiskLevelConfigDocument> findAllByOrderBySortOrderAsc();
}
