package com.bank.rating.persistence.repository;

import com.bank.rating.persistence.model.RuleSetDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface RuleSetRepository extends MongoRepository<RuleSetDocument, String> {

    List<RuleSetDocument> findByCustomerTypeAndStatus(String customerType, String status);

    Optional<RuleSetDocument> findFirstByCustomerTypeAndStatusOrderByVersionDesc(
            String customerType, String status);
}
