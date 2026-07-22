package com.bank.rating.api;

import com.bank.rating.api.dto.ChangeRequestDto;
import com.bank.rating.api.dto.CreateChangeRequestRequest;
import com.bank.rating.api.dto.ReviewCommentRequest;
import com.bank.rating.api.dto.UpdateChangeRequestRequest;
import com.bank.rating.domain.ChangeRequestStatus;
import com.bank.rating.domain.ChangeRequestType;
import com.bank.rating.security.RatingAuthorities;
import com.bank.rating.service.ChangeRequestService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/change-requests")
public class ChangeRequestController {

    private final ChangeRequestService changeRequestService;

    public ChangeRequestController(ChangeRequestService changeRequestService) {
        this.changeRequestService = changeRequestService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + RatingAuthorities.MAKER + "')")
    public ChangeRequestDto createDraft(@RequestBody CreateChangeRequestRequest request) {
        return changeRequestService.createDraft(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('" + RatingAuthorities.MAKER + "')")
    public ChangeRequestDto updateDraft(@PathVariable String id,
                                        @RequestBody UpdateChangeRequestRequest request) {
        return changeRequestService.updateDraft(id, request);
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAuthority('" + RatingAuthorities.MAKER + "')")
    public ChangeRequestDto submit(@PathVariable String id) {
        return changeRequestService.submit(id);
    }

    @PostMapping("/{id}/withdraw")
    @PreAuthorize("hasAuthority('" + RatingAuthorities.MAKER + "')")
    public ChangeRequestDto withdraw(@PathVariable String id) {
        return changeRequestService.withdraw(id);
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('" + RatingAuthorities.CHECKER + "')")
    public ChangeRequestDto approve(@PathVariable String id,
                                    @RequestBody(required = false) ReviewCommentRequest request) {
        String comment = request != null ? request.comment() : null;
        return changeRequestService.approve(id, comment);
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('" + RatingAuthorities.CHECKER + "')")
    public ChangeRequestDto reject(@PathVariable String id, @RequestBody ReviewCommentRequest request) {
        return changeRequestService.reject(id, request != null ? request.comment() : null);
    }

    @GetMapping("/pending")
    @PreAuthorize("hasAuthority('" + RatingAuthorities.CHECKER + "')")
    public List<ChangeRequestDto> pending() {
        return changeRequestService.list(
                ChangeRequestStatus.PENDING_REVIEW, false, true, null, null);
    }

    @GetMapping("/{id}")
    public ChangeRequestDto getById(@PathVariable String id) {
        return changeRequestService.getById(id);
    }

    @GetMapping
    public List<ChangeRequestDto> list(
            @RequestParam(required = false) ChangeRequestStatus status,
            @RequestParam(required = false, defaultValue = "false") boolean mine,
            @RequestParam(required = false, defaultValue = "false") boolean pendingForMe,
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false) ChangeRequestType requestType) {
        return changeRequestService.list(status, mine, pendingForMe, targetId, requestType);
    }
}
