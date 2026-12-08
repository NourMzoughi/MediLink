package com.medilink.forum.event;

import com.medilink.forum.entity.PostStatus;

import java.time.LocalDateTime;

/** Émis quand la modération (ou l'auteur) change le statut d'un post : HIDDEN, CLOSED, DELETED... */
public record PostStatusChangedEvent(
        Long postId,
        Long authorId,
        PostStatus oldStatus,
        PostStatus newStatus,
        String reason,
        LocalDateTime changedAt
) implements ForumEvent {

    @Override
    public String routingKey() {
        return "forum.post.status-changed";
    }
}
