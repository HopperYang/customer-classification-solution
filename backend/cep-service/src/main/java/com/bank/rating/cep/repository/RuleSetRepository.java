package com.bank.rating.cep.repository;

import com.bank.rating.cep.model.RuleSetDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface RuleSetRepository extends MongoRepository<RuleSetDocument, String> {

    List<RuleSetDocument> findByCustomerTypeAndStatus(String customerType, String status);

    Optional<RuleSetDocument> findFirstByCustomerTypeAndStatusOrderByVersionDesc(
            String customerType, String status);
}
