package com.medilink.forum.controller;

import com.medilink.forum.dto.NotificationResponse;
import com.medilink.forum.security.CurrentUser;
import com.medilink.forum.service.NotificationInboxService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/forum/notifications")
@Tag(name = "Notifications", description = "Notifications reçues via RabbitMQ (forum et événements de santé)")
public class ForumNotificationController {

    private final NotificationInboxService inbox;
    private final CurrentUser currentUser;

    public ForumNotificationController(NotificationInboxService inbox, CurrentUser currentUser) {
        this.inbox = inbox;
        this.currentUser = currentUser;
    }

    @GetMapping
    @Operation(summary = "Notifications de l'utilisateur (jeton requis si la sécurité est active)")
    public List<NotificationResponse> list(@RequestParam Long userId,
                                           @RequestParam(defaultValue = "30") int size) {
        currentUser.assertActsAs(userId);
        return inbox.visibleTo(userId, currentUser.isStaff(), size);
    }
}
