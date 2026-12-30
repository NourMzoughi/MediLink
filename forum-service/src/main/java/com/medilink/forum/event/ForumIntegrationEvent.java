package com.medilink.forum.event;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.UUID;

/**
 * Message JSON envoyé aux autres microservices (Événement & Volontariat, Notification).
 * Les champs nuls ne sont pas sérialisés. Exemple pour une nouvelle discussion :
 * <pre>
 * {
 *   "eventId": "5d0c...", "eventType": "FORUM_POST_CREATED", "occurredAt": "2026-12-01T13:00:00Z",
 *   "schemaVersion": 1, "source": "forum-service",
 *   "postId": 101, "authorId": 15, "title": "Campagne de don de sang", "category": "Don de sang"
 * }
 * </pre>
 * Les consommateurs dédupliquent par {@code eventId}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ForumIntegrationEvent(
        UUID eventId,
        ForumEventType eventType,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant occurredAt,
        int schemaVersion,
        String source,
        Long postId,
        Long authorId,
        String title,
        String category,
        Long commentId,
        /** Utilisateur à notifier (ex. l'auteur du post qui reçoit une réponse). */
        Long recipientId,
        Long reportId,
        Long reporterId,
        String reason,
        Long pendingReports,
        String oldStatus,
        String newStatus,
        /** Modération IA : score 0-100 et niveau (AUCUNE, FAIBLE, MOYENNE, ELEVEE). */
        Integer toxicityScore,
        String toxicityLevel
) {

    public static final int SCHEMA_VERSION = 1;
    public static final String SOURCE = "forum-service";

    public String routingKey() {
        return eventType.routingKey();
    }
}
