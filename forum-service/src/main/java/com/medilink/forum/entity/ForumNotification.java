package com.medilink.forum.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Notification reçue de RabbitMQ (file medilink.forum.notifications-inbox.v1) et affichée dans le front.
 * audience : ALL (tout le monde), USER (recipientId seulement) ou STAFF (modérateurs / admins).
 */
@Entity
@Table(name = "forum_notification", indexes = {
        @Index(name = "idx_forum_notification_recipient", columnList = "recipient_id"),
        @Index(name = "idx_forum_notification_created", columnList = "created_at")
})
public class ForumNotification {

    public enum Audience { ALL, USER, STAFF }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** eventId du message RabbitMQ : un message livré deux fois ne crée qu'une notification. */
    @Column(name = "event_id", nullable = false, unique = true)
    private UUID eventId;

    @Column(nullable = false, length = 60)
    private String type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Audience audience;

    @Column(name = "recipient_id")
    private Long recipientId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 1000)
    private String message;

    @Column(name = "post_id")
    private Long postId;

    @Column(name = "routing_key", length = 150)
    private String routingKey;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected ForumNotification() {
    }

    public ForumNotification(UUID eventId, String type, Audience audience, Long recipientId, String title,
                             String message, Long postId, String routingKey) {
        this.eventId = eventId;
        this.type = type;
        this.audience = audience;
        this.recipientId = recipientId;
        this.title = title;
        this.message = message;
        this.postId = postId;
        this.routingKey = routingKey;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public UUID getEventId() { return eventId; }
    public String getType() { return type; }
    public Audience getAudience() { return audience; }
    public Long getRecipientId() { return recipientId; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public Long getPostId() { return postId; }
    public String getRoutingKey() { return routingKey; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
