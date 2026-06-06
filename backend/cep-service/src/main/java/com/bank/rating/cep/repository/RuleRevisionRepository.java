package com.bank.rating.cep.repository;

import com.bank.rating.cep.model.RuleRevisionDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface RuleRevisionRepository extends MongoRepository<RuleRevisionDocument, String> {

    List<RuleRevisionDocument> findByRuleIdOrderByRevisionNumberDesc(String ruleId);

    Optional<RuleRevisionDocument> findFirstByRuleIdOrderByRevisionNumberDesc(String ruleId);
}
