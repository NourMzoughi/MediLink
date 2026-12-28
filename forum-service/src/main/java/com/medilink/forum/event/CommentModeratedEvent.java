package com.medilink.forum.event;

/**
 * Décision de l'administrateur sur un commentaire signalé : APPROVED (validé, il devient visible)
 * ou DELETED (supprimé). L'auteur du commentaire est notifié.
 */
public record CommentModeratedEvent(
        Long commentId,
        Long postId,
        Long commentAuthorId,
        String decision,
        String reason
) implements ForumEvent {

    @Override
    public String routingKey() {
        return "forum.comment.moderated";
    }
}
