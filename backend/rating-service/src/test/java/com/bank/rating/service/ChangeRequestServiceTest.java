package com.bank.rating.service;

import com.bank.rating.api.ForbiddenException;
import com.bank.rating.domain.*;
import com.bank.rating.persistence.StrategyStore;
import com.bank.rating.persistence.model.ChangeRequestDocument;
import com.bank.rating.persistence.repository.ChangeRequestRepository;
import com.bank.rating.security.CurrentUserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChangeRequestServiceTest {

    @Mock
    private ChangeRequestRepository changeRequestRepository;

    @Mock
    private StrategyStore strategyStore;

    @Mock
    private RuleDiffService ruleDiffService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private CurrentUserService currentUserService;

    @InjectMocks
    private ChangeRequestService changeRequestService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void approve_rejectsSelfApproval() {
        ChangeRequestDocument doc = pendingChangeRequest("cr_test01", "u_admin", "admin");
        when(changeRequestRepository.findById("cr_test01")).thenReturn(Optional.of(doc));
        when(currentUserService.requireUser()).thenReturn(
                new CurrentUserService.AuthenticatedUser("u_admin", "admin", List.of()));

        ForbiddenException ex = assertThrows(
                ForbiddenException.class,
                () -> changeRequestService.approve("cr_test01", "ok"));

        assertTrue(ex.getMessage().contains("职责分离"));
        verify(strategyStore, never()).applyApprovedRuleChange(any(), anyInt(), anyString(), anyString());
    }

    @Test
    void approve_appliesWhenCheckerIsDifferentUser() {
        ChangeRequestDocument doc = pendingChangeRequest("cr_test02", "u_maker", "maker");
        Rule afterRule = sampleRule("rule_1");
        when(changeRequestRepository.findById("cr_test02")).thenReturn(Optional.of(doc));
        when(currentUserService.requireUser()).thenReturn(
                new CurrentUserService.AuthenticatedUser("u_checker", "checker", List.of()));
        when(strategyStore.ruleFromSnapshot(doc.getSnapshotAfter())).thenReturn(afterRule);
        when(changeRequestRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        changeRequestService.approve("cr_test02", "approved");

        verify(strategyStore).applyApprovedRuleChange(afterRule, 2, "cr_test02", "checker");
        verify(notificationService).notifyMaker(
                eq("u_maker"), eq(NotificationType.CHANGE_APPROVED), eq("cr_test02"), anyString());
    }

    private ChangeRequestDocument pendingChangeRequest(String id, String makerUserId, String makerUsername) {
        ChangeRequestDocument doc = new ChangeRequestDocument();
        doc.setId(id);
        doc.setRequestType(ChangeRequestType.RULE_UPDATE);
        doc.setTargetType(ChangeTargetType.RULE);
        doc.setTargetId("rule_1");
        doc.setStatus(ChangeRequestStatus.PENDING_REVIEW);
        doc.setTitle("测试变更");
        doc.setBaseVersion(2);
        doc.setMaker(new ChangeRequestDocument.MakerInfo(makerUserId, makerUsername, null));
        doc.setSnapshotAfter(Map.of("id", "rule_1"));
        doc.setChanges(List.of(Map.of("field", "priority", "label", "优先级", "oldValue", "1", "newValue", "2")));
        return doc;
    }

    private Rule sampleRule(String id) {
        return new Rule(
                id, "ruleset_base", CustomerType.BASE, "测试规则", RuleType.THRESHOLD_RULE,
                2, true, "age", List.of(), null, null, null,
                null, null, "BUSINESS", false, null, null);
    }
}
