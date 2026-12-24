package com.medilink.forum.dto;

import com.medilink.forum.entity.ForumNotification;

import java.time.LocalDateTime;

public record NotificationResponse(
        Long id,
        String type,
        String audience,
        Long recipientId,
        String title,
        String message,
        Long postId,
        String routingKey,
        LocalDateTime createdAt
) {
    public static NotificationResponse of(ForumNotification n) {
        return new NotificationResponse(n.getId(), n.getType(), n.getAudience().name(), n.getRecipientId(),
                n.getTitle(), n.getMessage(), n.getPostId(), n.getRoutingKey(), n.getCreatedAt());
    }
}
