package com.bank.rating.persistence.repository;

import com.bank.rating.persistence.model.RuleRevisionDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface RuleRevisionRepository extends MongoRepository<RuleRevisionDocument, String> {

    List<RuleRevisionDocument> findByRuleIdOrderByRevisionNumberDesc(String ruleId);

    Optional<RuleRevisionDocument> findFirstByRuleIdOrderByRevisionNumberDesc(String ruleId);
}
