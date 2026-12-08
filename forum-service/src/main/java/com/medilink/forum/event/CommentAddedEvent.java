package com.medilink.forum.event;

import java.time.LocalDateTime;

/** Permet par exemple au service de notification de prévenir l'auteur du post. */
public record CommentAddedEvent(
        Long commentId,
        Long postId,
        Long postAuthorId,
        Long commentAuthorId,
        LocalDateTime createdAt
) implements ForumEvent {

    @Override
    public String routingKey() {
        return "forum.comment.added";
    }
}
