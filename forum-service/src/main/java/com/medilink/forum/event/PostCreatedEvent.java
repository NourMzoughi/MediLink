package com.medilink.forum.event;

import java.time.LocalDateTime;

public record PostCreatedEvent(
        Long postId,
        Long categoryId,
        String categoryName,
        Long authorId,
        String title,
        LocalDateTime createdAt
) implements ForumEvent {

    @Override
    public String routingKey() {
        return "forum.post.created";
    }
}
