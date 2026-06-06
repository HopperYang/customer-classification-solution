package com.bank.rating.cep.repository;

import com.bank.rating.cep.model.ScoreMappingDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface ScoreMappingRepository extends MongoRepository<ScoreMappingDocument, String> {

    Optional<ScoreMappingDocument> findFirstByCustomerTypeAndStatusOrderByIdDesc(
            String customerType, String status);
}
