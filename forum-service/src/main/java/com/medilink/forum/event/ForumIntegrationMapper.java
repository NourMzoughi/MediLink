package com.medilink.forum.event;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Traduit un événement interne du forum en un ou plusieurs messages d'intégration
 * pour les autres microservices.
 * <ul>
 *   <li>PostCreatedEvent        → FORUM_POST_CREATED</li>
 *   <li>CommentAddedEvent       → FORUM_COMMENT_ADDED (+ FORUM_REPLY_RECEIVED si l'auteur du post est une autre personne)</li>
 *   <li>PostReportedEvent       → FORUM_POST_REPORTED</li>
 *   <li>PostStatusChangedEvent  → FORUM_POST_STATUS_CHANGED</li>
 *   <li>CommentFlaggedEvent     → FORUM_COMMENT_FLAGGED (modération IA)</li>
 *   <li>CommentModeratedEvent   → FORUM_COMMENT_MODERATED (décision de l'administrateur, notifiée à l'auteur)</li>
 * </ul>
 */
public final class ForumIntegrationMapper {

    private ForumIntegrationMapper() {
    }

    public static List<ForumIntegrationEvent> toIntegrationEvents(ForumEvent event) {
        List<ForumIntegrationEvent> out = new ArrayList<>();
        if (event instanceof PostCreatedEvent e) {
            out.add(base(ForumEventType.FORUM_POST_CREATED, e.postId(), e.authorId(), e.title(), e.categoryName(),
                    null, null, null, null, null, null, null, null));
        } else if (event instanceof CommentAddedEvent e) {
            out.add(base(ForumEventType.FORUM_COMMENT_ADDED, e.postId(), e.commentAuthorId(), null, null,
                    e.commentId(), null, null, null, null, null, null, null));
            if (e.postAuthorId() != null && !Objects.equals(e.postAuthorId(), e.commentAuthorId())) {
                out.add(base(ForumEventType.FORUM_REPLY_RECEIVED, e.postId(), e.commentAuthorId(), null, null,
                        e.commentId(), e.postAuthorId(), null, null, null, null, null, null));
            }
        } else if (event instanceof PostReportedEvent e) {
            out.add(base(ForumEventType.FORUM_POST_REPORTED, e.postId(), null, null, null,
                    null, null, e.reportId(), e.reporterId(), e.reason(), e.pendingReports(), null, null));
        } else if (event instanceof PostStatusChangedEvent e) {
            out.add(base(ForumEventType.FORUM_POST_STATUS_CHANGED, e.postId(), null, null, null,
                    null, e.authorId(), null, null, e.reason(), null,
                    e.oldStatus() == null ? null : e.oldStatus().name(),
                    e.newStatus() == null ? null : e.newStatus().name()));
        } else if (event instanceof CommentFlaggedEvent e) {
            ForumIntegrationEvent b = base(ForumEventType.FORUM_COMMENT_FLAGGED, e.postId(), e.commentAuthorId(), null, null,
                    e.commentId(), null, null, null, e.categories(), null, null, null);
            out.add(withToxicity(b, e.toxicityScore(), e.toxicityLevel()));
        } else if (event instanceof CommentModeratedEvent e) {
            out.add(base(ForumEventType.FORUM_COMMENT_MODERATED, e.postId(), null, null, null,
                    e.commentId(), e.commentAuthorId(), null, null, e.reason(), null, null, e.decision()));
        }
        return out;
    }

    private static ForumIntegrationEvent withToxicity(ForumIntegrationEvent e, Integer score, String level) {
        return new ForumIntegrationEvent(e.eventId(), e.eventType(), e.occurredAt(), e.schemaVersion(), e.source(),
                e.postId(), e.authorId(), e.title(), e.category(), e.commentId(), e.recipientId(), e.reportId(),
                e.reporterId(), e.reason(), e.pendingReports(), e.oldStatus(), e.newStatus(), score, level);
    }

    private static ForumIntegrationEvent base(ForumEventType type, Long postId, Long authorId, String title,
                                              String category, Long commentId, Long recipientId, Long reportId,
                                              Long reporterId, String reason, Long pendingReports,
                                              String oldStatus, String newStatus) {
        return new ForumIntegrationEvent(UUID.randomUUID(), type, Instant.now(),
                ForumIntegrationEvent.SCHEMA_VERSION, ForumIntegrationEvent.SOURCE,
                postId, authorId, title, category, commentId, recipientId, reportId, reporterId,
                reason, pendingReports, oldStatus, newStatus, null, null);
    }
}
