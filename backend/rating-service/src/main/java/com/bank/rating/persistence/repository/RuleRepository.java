package com.bank.rating.persistence.repository;

import com.bank.rating.persistence.model.RuleDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface RuleRepository extends MongoRepository<RuleDocument, String> {

    List<RuleDocument> findByRuleSetId(String ruleSetId);

    List<RuleDocument> findByIdIn(List<String> ids);
}
