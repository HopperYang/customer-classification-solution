package com.bank.rating.persistence.repository;

import com.bank.rating.persistence.model.FieldSchemaDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface FieldSchemaRepository extends MongoRepository<FieldSchemaDocument, String> {
}
