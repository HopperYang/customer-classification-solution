package com.bank.rating.api;

import com.bank.rating.api.dto.NotificationDto;
import com.bank.rating.security.CurrentUserService;
import com.bank.rating.service.NotificationService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final CurrentUserService currentUserService;

    public NotificationController(NotificationService notificationService,
                                  CurrentUserService currentUserService) {
        this.notificationService = notificationService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public List<NotificationDto> list() {
        return notificationService.listForUser(currentUserService.requireUser());
    }

    @PostMapping("/{id}/read")
    public NotificationDto markRead(@PathVariable String id) {
        return notificationService.markRead(id, currentUserService.requireUser());
    }
}
