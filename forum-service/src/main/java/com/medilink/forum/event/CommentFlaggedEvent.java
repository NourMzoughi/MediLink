package com.medilink.forum.event;

/** Un commentaire a été signalé automatiquement par la modération IA (notification aux administrateurs). */
public record CommentFlaggedEvent(
        Long commentId,
        Long postId,
        Long commentAuthorId,
        int toxicityScore,
        String toxicityLevel,
        String categories
) implements ForumEvent {

    @Override
    public String routingKey() {
        return "forum.comment.flagged";
    }
}
