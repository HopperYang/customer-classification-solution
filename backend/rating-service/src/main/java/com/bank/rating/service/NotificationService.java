package com.bank.rating.service;

import com.bank.rating.api.dto.NotificationDto;
import com.bank.rating.domain.NotificationAudience;
import com.bank.rating.domain.NotificationType;
import com.bank.rating.persistence.model.NotificationDocument;
import com.bank.rating.persistence.repository.NotificationRepository;
import com.bank.rating.security.CurrentUserService;
import com.bank.rating.security.RatingAuthorities;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    public void notifyCheckers(String changeRequestId, String title) {
        NotificationDocument doc = new NotificationDocument();
        doc.setId(generateId());
        doc.setType(NotificationType.CHANGE_SUBMITTED);
        doc.setChangeRequestId(changeRequestId);
        doc.setTitle("待审批：" + title);
        doc.setAudience(NotificationAudience.AUTHORITY_CHECKER);
        doc.setCreatedAt(Instant.now());
        notificationRepository.save(doc);
    }

    public void notifyMaker(String recipientUserId, NotificationType type, String changeRequestId, String title) {
        NotificationDocument doc = new NotificationDocument();
        doc.setId(generateId());
        doc.setType(type);
        doc.setChangeRequestId(changeRequestId);
        doc.setTitle(title);
        doc.setRecipientUserId(recipientUserId);
        doc.setCreatedAt(Instant.now());
        notificationRepository.save(doc);
    }

    public List<NotificationDto> listForUser(CurrentUserService.AuthenticatedUser user) {
        List<NotificationDocument> docs = new ArrayList<>();
        if (user.authorities().contains(RatingAuthorities.CHECKER)) {
            docs.addAll(notificationRepository.findByAudienceOrderByCreatedAtDesc(
                    NotificationAudience.AUTHORITY_CHECKER));
        }
        docs.addAll(notificationRepository.findByRecipientUserIdOrderByCreatedAtDesc(user.userId()));

        return docs.stream()
                .sorted(Comparator.comparing(NotificationDocument::getCreatedAt).reversed())
                .map(doc -> toDto(doc, user.userId()))
                .distinct()
                .toList();
    }

    public NotificationDto markRead(String id, CurrentUserService.AuthenticatedUser user) {
        NotificationDocument doc = notificationRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("通知不存在: " + id));
        if (doc.getReadBy() == null) {
            doc.setReadBy(new ArrayList<>());
        }
        if (!doc.getReadBy().contains(user.userId())) {
            doc.getReadBy().add(user.userId());
            notificationRepository.save(doc);
        }
        return toDto(doc, user.userId());
    }

    private NotificationDto toDto(NotificationDocument doc, String userId) {
        boolean read = doc.getReadBy() != null && doc.getReadBy().contains(userId);
        return new NotificationDto(
                doc.getId(),
                doc.getType(),
                doc.getChangeRequestId(),
                doc.getTitle(),
                read,
                doc.getCreatedAt());
    }

    private String generateId() {
        return "ntf_" + UUID.randomUUID().toString().substring(0, 8);
    }
}
