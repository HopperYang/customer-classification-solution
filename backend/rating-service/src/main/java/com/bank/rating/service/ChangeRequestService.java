package com.bank.rating.service;

import com.bank.rating.api.ConflictException;
import com.bank.rating.api.ForbiddenException;
import com.bank.rating.api.dto.ChangeRequestDto;
import com.bank.rating.api.dto.CreateChangeRequestRequest;
import com.bank.rating.api.dto.RuleChangeDto;
import com.bank.rating.api.dto.UpdateChangeRequestRequest;
import com.bank.rating.domain.*;
import com.bank.rating.persistence.StrategyStore;
import com.bank.rating.persistence.model.ChangeRequestDocument;
import com.bank.rating.persistence.repository.ChangeRequestRepository;
import com.bank.rating.security.CurrentUserService;
import com.bank.rating.security.RatingAuthorities;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.stream.Stream;

@Service
public class ChangeRequestService {

    private static final String RULE_UPDATE_NOTE =
            "变更已提交复核，待 Checker 批准后生效。请使用 /api/change-requests 查看进度。";

    private final ChangeRequestRepository changeRequestRepository;
    private final StrategyStore strategyStore;
    private final RuleDiffService ruleDiffService;
    private final NotificationService notificationService;
    private final CurrentUserService currentUserService;

    public ChangeRequestService(ChangeRequestRepository changeRequestRepository,
                                StrategyStore strategyStore,
                                RuleDiffService ruleDiffService,
                                NotificationService notificationService,
                                CurrentUserService currentUserService) {
        this.changeRequestRepository = changeRequestRepository;
        this.strategyStore = strategyStore;
        this.ruleDiffService = ruleDiffService;
        this.notificationService = notificationService;
        this.currentUserService = currentUserService;
    }

    public ChangeRequestDto createDraft(CreateChangeRequestRequest request) {
        if (request.requestType() != ChangeRequestType.RULE_UPDATE) {
            throw new IllegalArgumentException("MVP 仅支持 RULE_UPDATE");
        }
        CurrentUserService.AuthenticatedUser user = currentUserService.requireUser();
        Rule existing = loadEditableRule(request.targetId());
        Rule after = ruleFromSnapshot(request.snapshotAfter(), request.targetId());
        ChangeRequestDocument doc = newChangeRequest(
                request.requestType(),
                request.targetId(),
                request.title(),
                request.reason(),
                existing,
                after,
                user,
                ChangeRequestStatus.DRAFT,
                null);
        return toDto(changeRequestRepository.save(doc), null);
    }

    public ChangeRequestDto updateDraft(String id, UpdateChangeRequestRequest request) {
        ChangeRequestDocument doc = loadEditableDraft(id);
        assertMakerOwnership(doc);
        Rule existing = loadEditableRule(doc.getTargetId());
        Rule after = ruleFromSnapshot(request.snapshotAfter(), doc.getTargetId());
        applyRuleSnapshots(doc, existing, after);
        if (request.title() != null) {
            doc.setTitle(request.title());
        }
        if (request.reason() != null) {
            doc.setReason(request.reason());
        }
        doc.setUpdatedAt(Instant.now());
        return toDto(changeRequestRepository.save(doc), null);
    }

    public ChangeRequestDto submit(String id) {
        ChangeRequestDocument doc = loadForSubmit(id);
        assertMakerOwnership(doc);
        assertNoPendingForTarget(doc.getTargetId(), doc.getId());
        Rule existing = loadEditableRule(doc.getTargetId());
        Rule after = strategyStore.ruleFromSnapshot(doc.getSnapshotAfter());
        applyRuleSnapshots(doc, existing, after);
        doc.setBaseVersion(strategyStore.getRuleConfigVersion(doc.getTargetId()));
        doc.setStatus(ChangeRequestStatus.PENDING_REVIEW);
        Instant now = Instant.now();
        if (doc.getMaker().getSubmittedAt() == null) {
            doc.getMaker().setSubmittedAt(now);
        }
        doc.setUpdatedAt(now);
        ChangeRequestDocument saved = changeRequestRepository.save(doc);
        notificationService.notifyCheckers(saved.getId(), saved.getTitle());
        return toDto(saved, null);
    }

    public ChangeRequestDto withdraw(String id) {
        ChangeRequestDocument doc = loadById(id);
        if (doc.getStatus() != ChangeRequestStatus.PENDING_REVIEW) {
            throw new IllegalArgumentException("仅待复核状态可撤回");
        }
        assertMakerOwnership(doc);
        doc.setStatus(ChangeRequestStatus.DRAFT);
        doc.getMaker().setSubmittedAt(null);
        doc.setBaseVersion(null);
        doc.setUpdatedAt(Instant.now());
        return toDto(changeRequestRepository.save(doc), null);
    }

    public ChangeRequestDto approve(String id, String comment) {
        ChangeRequestDocument doc = loadById(id);
        if (doc.getStatus() == ChangeRequestStatus.APPROVED) {
            throw new ConflictException("变更单已批准");
        }
        if (doc.getStatus() != ChangeRequestStatus.PENDING_REVIEW) {
            throw new IllegalArgumentException("仅待复核状态可批准");
        }
        CurrentUserService.AuthenticatedUser checker = currentUserService.requireUser();
        if (Objects.equals(checker.userId(), doc.getMaker().getUserId())) {
            throw new ForbiddenException("职责分离：不能批准自己提交的变更单");
        }
        Rule after = strategyStore.ruleFromSnapshot(doc.getSnapshotAfter());
        strategyStore.applyApprovedRuleChange(
                after,
                doc.getBaseVersion() != null ? doc.getBaseVersion() : strategyStore.getRuleConfigVersion(doc.getTargetId()),
                doc.getId(),
                checker.username());
        writeRevisionIfPossible(doc, checker.username());
        doc.setStatus(ChangeRequestStatus.APPROVED);
        doc.setChecker(new ChangeRequestDocument.CheckerInfo(
                checker.userId(), checker.username(), Instant.now(), comment));
        doc.setUpdatedAt(Instant.now());
        ChangeRequestDocument saved = changeRequestRepository.save(doc);
        notificationService.notifyMaker(
                saved.getMaker().getUserId(),
                NotificationType.CHANGE_APPROVED,
                saved.getId(),
                "已批准：" + saved.getTitle());
        return toDto(saved, null);
    }

    public ChangeRequestDto reject(String id, String comment) {
        if (comment == null || comment.isBlank()) {
            throw new IllegalArgumentException("驳回意见不能为空");
        }
        ChangeRequestDocument doc = loadById(id);
        if (doc.getStatus() != ChangeRequestStatus.PENDING_REVIEW) {
            throw new IllegalArgumentException("仅待复核状态可驳回");
        }
        CurrentUserService.AuthenticatedUser checker = currentUserService.requireUser();
        if (Objects.equals(checker.userId(), doc.getMaker().getUserId())) {
            throw new ForbiddenException("职责分离：不能驳回自己提交的变更单");
        }
        doc.setStatus(ChangeRequestStatus.REJECTED);
        doc.setChecker(new ChangeRequestDocument.CheckerInfo(
                checker.userId(), checker.username(), Instant.now(), comment));
        doc.setUpdatedAt(Instant.now());
        ChangeRequestDocument saved = changeRequestRepository.save(doc);
        notificationService.notifyMaker(
                saved.getMaker().getUserId(),
                NotificationType.CHANGE_REJECTED,
                saved.getId(),
                "已驳回：" + saved.getTitle());
        return toDto(saved, null);
    }

    public List<ChangeRequestDto> list(ChangeRequestStatus status,
                                       boolean mine,
                                       boolean pendingForMe,
                                       String targetId,
                                       ChangeRequestType requestType) {
        CurrentUserService.AuthenticatedUser user = currentUserService.requireUser();
        Stream<ChangeRequestDocument> stream = changeRequestRepository.findAll().stream();
        if (status != null) {
            stream = stream.filter(doc -> doc.getStatus() == status);
        }
        if (mine) {
            stream = stream.filter(doc -> doc.getMaker() != null
                    && Objects.equals(doc.getMaker().getUserId(), user.userId()));
        }
        if (pendingForMe) {
            if (!currentUserService.hasAuthority(user, RatingAuthorities.CHECKER)) {
                throw new ForbiddenException("需要 CHECKER 权限查看待办");
            }
            stream = stream.filter(doc -> doc.getStatus() == ChangeRequestStatus.PENDING_REVIEW
                    && doc.getMaker() != null
                    && !Objects.equals(doc.getMaker().getUserId(), user.userId()));
        }
        if (targetId != null && !targetId.isBlank()) {
            stream = stream.filter(doc -> targetId.equals(doc.getTargetId()));
        }
        if (requestType != null) {
            stream = stream.filter(doc -> doc.getRequestType() == requestType);
        }
        return stream
                .sorted(Comparator.comparing(ChangeRequestDocument::getUpdatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(doc -> toDto(doc, null))
                .toList();
    }

    public ChangeRequestDto getById(String id) {
        return toDto(loadById(id), null);
    }

    public ChangeRequestDto createAndSubmitRuleUpdate(String ruleId, Rule proposedRule) {
        CurrentUserService.AuthenticatedUser user = currentUserService.requireUser();
        Rule existing = loadEditableRule(ruleId);
        Rule after = normalizeRule(ruleId, proposedRule);
        assertNoPendingForTarget(ruleId, null);
        ChangeRequestDocument doc = newChangeRequest(
                ChangeRequestType.RULE_UPDATE,
                ruleId,
                "更新规则：" + after.name(),
                null,
                existing,
                after,
                user,
                ChangeRequestStatus.PENDING_REVIEW,
                strategyStore.getRuleConfigVersion(ruleId));
        Instant now = Instant.now();
        doc.getMaker().setSubmittedAt(now);
        ChangeRequestDocument saved = changeRequestRepository.save(doc);
        notificationService.notifyCheckers(saved.getId(), saved.getTitle());
        return toDto(saved, RULE_UPDATE_NOTE);
    }

    private ChangeRequestDocument newChangeRequest(ChangeRequestType requestType,
                                                   String targetId,
                                                   String title,
                                                   String reason,
                                                   Rule existing,
                                                   Rule after,
                                                   CurrentUserService.AuthenticatedUser user,
                                                   ChangeRequestStatus status,
                                                   Integer baseVersion) {
        Instant now = Instant.now();
        ChangeRequestDocument doc = new ChangeRequestDocument();
        doc.setId(generateId());
        doc.setRequestType(requestType);
        doc.setTargetType(ChangeTargetType.RULE);
        doc.setTargetId(targetId);
        doc.setStatus(status);
        doc.setTitle(title != null && !title.isBlank() ? title : "规则变更：" + targetId);
        doc.setReason(reason);
        doc.setMaker(new ChangeRequestDocument.MakerInfo(user.userId(), user.username(), null));
        doc.setChecker(new ChangeRequestDocument.CheckerInfo());
        doc.setCreatedAt(now);
        doc.setUpdatedAt(now);
        doc.setBaseVersion(baseVersion);
        applyRuleSnapshots(doc, existing, after);
        return doc;
    }

    private void applyRuleSnapshots(ChangeRequestDocument doc, Rule existing, Rule after) {
        doc.setSnapshotBefore(strategyStore.ruleToSnapshot(existing));
        doc.setSnapshotAfter(strategyStore.ruleToSnapshot(after));
        doc.setChanges(toChangeMaps(ruleDiffService.diff(existing, after)));
    }

    private Rule loadEditableRule(String ruleId) {
        Rule existing = strategyStore.getRule(ruleId);
        if (existing.isRegulatory()) {
            throw new ForbiddenException("监管规则不允许修改: " + ruleId);
        }
        return existing;
    }

    private ChangeRequestDocument loadById(String id) {
        return changeRequestRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("变更单不存在: " + id));
    }

    private ChangeRequestDocument loadEditableDraft(String id) {
        ChangeRequestDocument doc = loadById(id);
        if (doc.getStatus() != ChangeRequestStatus.DRAFT && doc.getStatus() != ChangeRequestStatus.REJECTED) {
            throw new IllegalArgumentException("仅草稿或已驳回状态可编辑");
        }
        return doc;
    }

    private ChangeRequestDocument loadForSubmit(String id) {
        ChangeRequestDocument doc = loadById(id);
        if (doc.getStatus() != ChangeRequestStatus.DRAFT && doc.getStatus() != ChangeRequestStatus.REJECTED) {
            throw new IllegalArgumentException("仅草稿或已驳回状态可提交");
        }
        return doc;
    }

    private void assertMakerOwnership(ChangeRequestDocument doc) {
        CurrentUserService.AuthenticatedUser user = currentUserService.requireUser();
        if (doc.getMaker() == null || !Objects.equals(doc.getMaker().getUserId(), user.userId())) {
            throw new ForbiddenException("仅本人可操作该变更单");
        }
    }

    private void assertNoPendingForTarget(String targetId, String excludeId) {
        changeRequestRepository.findByTargetIdAndStatus(targetId, ChangeRequestStatus.PENDING_REVIEW)
                .filter(existing -> excludeId == null || !existing.getId().equals(excludeId))
                .ifPresent(existing -> {
                    throw new ConflictException("目标已有待复核变更单: " + existing.getId());
                });
    }

    private void writeRevisionIfPossible(ChangeRequestDocument doc, String changedBy) {
        List<Map<String, Object>> changes = doc.getChanges();
        if (changes == null || changes.isEmpty()) {
            return;
        }
        Map<String, Object> revisionBody = new LinkedHashMap<>();
        revisionBody.put("changedBy", changedBy);
        revisionBody.put("changeCount", changes.size());
        revisionBody.put("summary", summarizeChanges(changes));
        revisionBody.put("snapshotBefore", doc.getSnapshotBefore());
        revisionBody.put("snapshotAfter", doc.getSnapshotAfter());
        revisionBody.put("changes", changes);
        revisionBody.put("changeRequestId", doc.getId());
        strategyStore.saveRuleRevision(doc.getTargetId(), revisionBody);
    }

    private String summarizeChanges(List<Map<String, Object>> changes) {
        if (changes.isEmpty()) {
            return "无变更";
        }
        if (changes.size() <= 3) {
            return String.join("；", changes.stream()
                    .map(item -> String.valueOf(item.get("label")))
                    .toList());
        }
        return changes.get(0).get("label") + " 等 " + changes.size() + " 项变更";
    }

    private List<Map<String, Object>> toChangeMaps(List<RuleChangeDto> changes) {
        return changes.stream()
                .map(change -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("field", change.field());
                    map.put("label", change.label());
                    map.put("oldValue", change.oldValue());
                    map.put("newValue", change.newValue());
                    return map;
                })
                .toList();
    }

    private Rule ruleFromSnapshot(Map<String, Object> snapshot, String targetId) {
        if (snapshot == null || snapshot.isEmpty()) {
            throw new IllegalArgumentException("snapshotAfter 不能为空");
        }
        Rule rule = strategyStore.ruleFromSnapshot(snapshot);
        return normalizeRule(targetId, rule);
    }

    private Rule normalizeRule(String ruleId, Rule rule) {
        return new Rule(
                ruleId,
                rule.ruleSetId(),
                rule.customerType(),
                rule.name(),
                rule.ruleType(),
                rule.priority(),
                rule.enabled(),
                rule.field(),
                rule.segments(),
                rule.enumScores(),
                rule.condition(),
                rule.action(),
                rule.inheritanceMode(),
                rule.baseRuleId(),
                rule.ruleCategory(),
                rule.locked(),
                rule.description(),
                rule.regulationRef());
    }

    private ChangeRequestDto toDto(ChangeRequestDocument doc, String note) {
        ChangeRequestDocument.MakerInfo maker = doc.getMaker();
        ChangeRequestDocument.CheckerInfo checker = doc.getChecker();
        return new ChangeRequestDto(
                doc.getId(),
                doc.getRequestType(),
                doc.getTargetType(),
                doc.getTargetId(),
                doc.getStatus(),
                doc.getTitle(),
                doc.getReason(),
                doc.getSnapshotBefore(),
                doc.getSnapshotAfter(),
                doc.getChanges(),
                maker != null ? new ChangeRequestDto.MakerDto(
                        maker.getUserId(), maker.getUsername(), maker.getSubmittedAt()) : null,
                checker != null && checker.getUserId() != null
                        ? new ChangeRequestDto.CheckerDto(
                                checker.getUserId(), checker.getUsername(),
                                checker.getReviewedAt(), checker.getComment())
                        : null,
                doc.getCreatedAt(),
                doc.getUpdatedAt(),
                doc.getBaseVersion(),
                note);
    }

    private String generateId() {
        return "cr_" + UUID.randomUUID().toString().substring(0, 8);
    }
}
