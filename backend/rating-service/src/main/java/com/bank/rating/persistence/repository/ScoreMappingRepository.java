package com.bank.rating.persistence.repository;

import com.bank.rating.persistence.model.ScoreMappingDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface ScoreMappingRepository extends MongoRepository<ScoreMappingDocument, String> {

    Optional<ScoreMappingDocument> findFirstByCustomerTypeAndStatusOrderByIdDesc(
            String customerType, String status);
}
