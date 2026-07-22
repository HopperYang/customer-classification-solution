package com.bank.rating.persistence.repository;

import com.bank.rating.persistence.model.BranchDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface BranchRepository extends MongoRepository<BranchDocument, String> {
    List<BranchDocument> findByCityCode(String cityCode);
    List<BranchDocument> findByBranchNameContainingIgnoreCase(String name);
}
