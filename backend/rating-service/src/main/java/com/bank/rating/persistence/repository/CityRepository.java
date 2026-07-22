package com.bank.rating.persistence.repository;

import com.bank.rating.persistence.model.CityDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface CityRepository extends MongoRepository<CityDocument, String> {
    List<CityDocument> findByCityNameContainingIgnoreCase(String cityName);
    List<CityDocument> findByCityCodeStartingWith(String prefix);
}
