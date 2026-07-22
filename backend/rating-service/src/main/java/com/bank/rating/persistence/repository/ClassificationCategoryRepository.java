package com.bank.rating.persistence.repository;

import com.bank.rating.persistence.model.ClassificationCategoryDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ClassificationCategoryRepository extends MongoRepository<ClassificationCategoryDocument, String> {

    List<ClassificationCategoryDocument> findByValidStatusOrderByRatingInputFieldCodeAsc(int validStatus);

    List<ClassificationCategoryDocument> findByRatingInputSetCodeAndValidStatusOrderByRatingInputFieldCodeAsc(
            String ratingInputSetCode, int validStatus);

    Optional<ClassificationCategoryDocument> findByRatingInputSetCodeAndRatingInputFieldCode(
            String ratingInputSetCode, String ratingInputFieldCode);
}
