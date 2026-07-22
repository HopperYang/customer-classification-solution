package com.bank.rating.persistence.repository;

import com.bank.rating.persistence.model.RatingRecordDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface RatingRecordRepository extends MongoRepository<RatingRecordDocument, String> {

    Optional<RatingRecordDocument> findByRequestId(String requestId);

    List<RatingRecordDocument> findByCustomerIdOrderByEvaluatedAtDesc(String customerId);
}
