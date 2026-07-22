package com.bank.rating.persistence.repository;

import com.bank.rating.domain.NotificationAudience;
import com.bank.rating.persistence.model.NotificationDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface NotificationRepository extends MongoRepository<NotificationDocument, String> {

    List<NotificationDocument> findByAudienceOrderByCreatedAtDesc(NotificationAudience audience);

    List<NotificationDocument> findByRecipientUserIdOrderByCreatedAtDesc(String recipientUserId);
}
