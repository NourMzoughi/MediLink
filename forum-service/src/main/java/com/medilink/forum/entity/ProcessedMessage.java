package com.medilink.forum.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * "Inbox" du forum : identifiants des messages RabbitMQ déjà traités.
 * RabbitMQ peut livrer deux fois le même message : on l'ignore si son eventId est déjà ici.
 */
@Entity
@Table(name = "forum_processed_message")
public class ProcessedMessage {

    @Id
    private UUID id;

    @Column(name = "message_type", nullable = false, length = 100)
    private String messageType;

    /** Publication du forum créée à partir de ce message (si applicable). */
    @Column(name = "post_id")
    private Long postId;

    @Column(name = "processed_at", nullable = false)
    private LocalDateTime processedAt;

    protected ProcessedMessage() {
    }

    public ProcessedMessage(UUID id, String messageType, Long postId) {
        this.id = id;
        this.messageType = messageType;
        this.postId = postId;
        this.processedAt = LocalDateTime.now();
    }

    public UUID getId() { return id; }
    public String getMessageType() { return messageType; }
    public Long getPostId() { return postId; }
    public LocalDateTime getProcessedAt() { return processedAt; }
}
