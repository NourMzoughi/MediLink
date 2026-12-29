package com.medilink.forum.event;

import java.time.LocalDateTime;

public record PostReportedEvent(
        Long reportId,
        Long postId,
        Long reporterId,
        String reason,
        long pendingReports,
        LocalDateTime createdAt
) implements ForumEvent {

    @Override
    public String routingKey() {
        return "forum.post.reported";
    }
}
