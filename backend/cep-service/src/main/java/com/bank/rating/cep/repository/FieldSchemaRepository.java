package com.bank.rating.cep.repository;

import com.bank.rating.cep.model.FieldSchemaDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface FieldSchemaRepository extends MongoRepository<FieldSchemaDocument, String> {
}
