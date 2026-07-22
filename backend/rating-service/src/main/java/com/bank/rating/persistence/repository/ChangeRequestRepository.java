package com.bank.rating.persistence.repository;

import com.bank.rating.domain.ChangeRequestStatus;
import com.bank.rating.persistence.model.ChangeRequestDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ChangeRequestRepository extends MongoRepository<ChangeRequestDocument, String> {

    Optional<ChangeRequestDocument> findByTargetIdAndStatus(String targetId, ChangeRequestStatus status);

    List<ChangeRequestDocument> findByMaker_UserId(String userId);

    List<ChangeRequestDocument> findByStatus(ChangeRequestStatus status);

    List<ChangeRequestDocument> findByStatusAndMaker_UserIdNot(ChangeRequestStatus status, String userId);
}
