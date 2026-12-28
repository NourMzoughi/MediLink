package com.medilink.forum.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.medilink.forum.dto.NotificationResponse;
import com.medilink.forum.entity.ForumNotification;
import com.medilink.forum.entity.ForumNotification.Audience;
import com.medilink.forum.repository.ForumNotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Centre de notifications : transforme les messages RabbitMQ (forum + événements de santé)
 * en notifications lisibles, stockées une seule fois par eventId, puis lues par le front.
 */
@Service
public class NotificationInboxService {

    private static final Logger log = LoggerFactory.getLogger(NotificationInboxService.class);

    private final ForumNotificationRepository repository;

    public NotificationInboxService(ForumNotificationRepository repository) {
        this.repository = repository;
    }

    /** @return true si une nouvelle notification a été enregistrée. */
    @Transactional
    public boolean record(JsonNode message, String routingKey) {
        Optional<ForumNotification> notification = toNotification(message, routingKey);
        if (notification.isEmpty()) {
            return false;
        }
        ForumNotification n = notification.get();
        if (repository.existsByEventId(n.getEventId())) {
            log.info("Notification déjà reçue (eventId {}), ignorée", n.getEventId());
            return false;
        }
        try {
            repository.saveAndFlush(n);
        } catch (DataIntegrityViolationException duplicate) {
            return false;
        }
        log.info("Notification {} [{}] enregistrée : {}", n.getType(), n.getAudience(), n.getTitle());
        return true;
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> visibleTo(Long userId, boolean staff, int size) {
        int limit = Math.max(1, Math.min(size, 100));
        return repository.findVisibleTo(userId, staff, PageRequest.of(0, limit)).stream()
                .map(NotificationResponse::of).toList();
    }

    /** Traduction message RabbitMQ → notification (vide si le message n'intéresse personne). */
    public static Optional<ForumNotification> toNotification(JsonNode m, String routingKey) {
        if (m == null || !m.hasNonNull("eventId") || !m.hasNonNull("eventType")) {
            return Optional.empty();
        }
        UUID eventId;
        try {
            eventId = UUID.fromString(m.get("eventId").asText());
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
        String type = m.get("eventType").asText();
        Long postId = longOrNull(m, "postId");
        String post = postId == null ? "une discussion" : "la discussion n°" + postId;

        return switch (type) {
            case "FORUM_POST_CREATED" -> Optional.of(new ForumNotification(eventId, type, Audience.ALL, null,
                    "Nouvelle discussion : " + text(m, "title", "sans titre"),
                    "Publiée par l'utilisateur #" + longOrNull(m, "authorId") + " dans « " + text(m, "category", "?") + " ».",
                    postId, routingKey));
            case "FORUM_REPLY_RECEIVED" -> Optional.of(new ForumNotification(eventId, type, Audience.USER,
                    longOrNull(m, "recipientId"),
                    "Nouvelle réponse à votre discussion",
                    "L'utilisateur #" + longOrNull(m, "authorId") + " a répondu à " + post + ".",
                    postId, routingKey));
            case "FORUM_POST_REPORTED" -> Optional.of(new ForumNotification(eventId, type, Audience.STAFF, null,
                    "Signalement à traiter",
                    "L'utilisateur #" + longOrNull(m, "reporterId") + " a signalé " + post + " : « "
                            + text(m, "reason", "sans motif") + " » (" + longOrNull(m, "pendingReports") + " en attente).",
                    postId, routingKey));
            case "FORUM_POST_STATUS_CHANGED" -> Optional.of(new ForumNotification(eventId, type, Audience.USER,
                    longOrNull(m, "recipientId"),
                    "Statut de votre discussion modifié",
                    "La discussion n°" + postId + " est passée de " + text(m, "oldStatus", "?") + " à "
                            + text(m, "newStatus", "?") + (m.hasNonNull("reason") ? " : " + m.get("reason").asText() : "."),
                    postId, routingKey));
            case "FORUM_COMMENT_FLAGGED" -> Optional.of(new ForumNotification(eventId, type, Audience.STAFF, null,
                    "🛡️ Commentaire signalé par l'IA (toxicité " + text(m, "toxicityScore", "?") + "/100)",
                    "Le commentaire n°" + longOrNull(m, "commentId") + " de l'utilisateur #" + longOrNull(m, "authorId")
                            + " sur " + post + " est en attente de modération (niveau "
                            + text(m, "toxicityLevel", "?") + " · " + text(m, "reason", "propos inapproprié") + ").",
                    postId, routingKey));
            case "FORUM_COMMENT_MODERATED" -> {
                boolean approved = "APPROVED".equals(text(m, "newStatus", ""));
                yield Optional.of(new ForumNotification(eventId, type, Audience.USER, longOrNull(m, "recipientId"),
                        approved ? "Votre commentaire a été validé" : "Votre commentaire a été supprimé par la modération",
                        approved ? "Après vérification, votre commentaire sur " + post + " est maintenant visible par tous."
                                : "Votre commentaire sur " + post + " ne respectait pas les règles du forum"
                                  + (m.hasNonNull("reason") ? " : " + m.get("reason").asText() : ".")
                                  + " Merci de rester respectueux.",
                        postId, routingKey));
            }
            case "HealthEventPublished" -> {
                JsonNode e = m.path("healthEvent");
                String title = e.hasNonNull("title") ? e.get("title").asText() : "Événement n°" + longOrNull(m, "healthEventId");
                String details = String.join(" · ", List.of(
                        text(e, "type", "événement"), text(e, "city", "lieu à préciser"),
                        e.hasNonNull("startDate") ? e.get("startDate").asText().replace('T', ' ') : "date à préciser"));
                yield Optional.of(new ForumNotification(eventId, type, Audience.ALL, null,
                        "Nouvel événement de santé : " + title, details + " (module Événements & Volontariat).",
                        null, routingKey));
            }
            default -> Optional.empty(); // FORUM_COMMENT_ADDED : déjà couvert par FORUM_REPLY_RECEIVED
        };
    }

    private static Long longOrNull(JsonNode n, String field) {
        return n.hasNonNull(field) ? n.get(field).asLong() : null;
    }

    private static String text(JsonNode n, String field, String fallback) {
        return n.hasNonNull(field) && !n.get(field).asText().isBlank() ? n.get(field).asText() : fallback;
    }
}
