package com.medilink.forum.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Commentaire (réponse) sur une publication.
 * authorId provient du microservice Utilisateur.
 */
@Entity
@Table(name = "forum_comment", indexes = {
        @Index(name = "idx_comment_post", columnList = "post_id")
})
public class ForumComment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** postId */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "post_id", nullable = false)
    private ForumPost post;

    @Column(name = "author_id", nullable = false)
    private Long authorId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // ---- modération IA (null pour les anciens commentaires : traités comme VISIBLE) ----
    @Enumerated(EnumType.STRING)
    @Column(name = "moderation_status", length = 12)
    private CommentModerationStatus moderationStatus;

    @Column(name = "toxicity_score")
    private Integer toxicityScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "toxicity_level", length = 10)
    private com.medilink.forum.moderation.ToxicityLevel toxicityLevel;

    /** Catégories détectées, séparées par « | ». */
    @Column(name = "toxicity_categories", length = 300)
    private String toxicityCategories;

    /** Termes offensants trouvés par le lexique, séparés par « | ». */
    @Column(name = "flagged_terms", length = 300)
    private String flaggedTerms;

    @Column(name = "moderation_explanation", length = 1000)
    private String moderationExplanation;

    @Column(name = "moderation_engine", length = 40)
    private String moderationEngine;

    @Column(name = "moderated_by")
    private Long moderatedBy;

    @Column(name = "moderated_at")
    private LocalDateTime moderatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public ForumPost getPost() { return post; }
    public void setPost(ForumPost post) { this.post = post; }

    public Long getAuthorId() { return authorId; }
    public void setAuthorId(Long authorId) { this.authorId = authorId; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public CommentModerationStatus getModerationStatus() {
        return moderationStatus == null ? CommentModerationStatus.VISIBLE : moderationStatus;
    }
    public void setModerationStatus(CommentModerationStatus moderationStatus) { this.moderationStatus = moderationStatus; }
    public Integer getToxicityScore() { return toxicityScore; }
    public void setToxicityScore(Integer toxicityScore) { this.toxicityScore = toxicityScore; }
    public com.medilink.forum.moderation.ToxicityLevel getToxicityLevel() { return toxicityLevel; }
    public void setToxicityLevel(com.medilink.forum.moderation.ToxicityLevel toxicityLevel) { this.toxicityLevel = toxicityLevel; }
    public String getToxicityCategories() { return toxicityCategories; }
    public void setToxicityCategories(String toxicityCategories) { this.toxicityCategories = toxicityCategories; }
    public String getFlaggedTerms() { return flaggedTerms; }
    public void setFlaggedTerms(String flaggedTerms) { this.flaggedTerms = flaggedTerms; }
    public String getModerationExplanation() { return moderationExplanation; }
    public void setModerationExplanation(String moderationExplanation) { this.moderationExplanation = moderationExplanation; }
    public String getModerationEngine() { return moderationEngine; }
    public void setModerationEngine(String moderationEngine) { this.moderationEngine = moderationEngine; }
    public Long getModeratedBy() { return moderatedBy; }
    public void setModeratedBy(Long moderatedBy) { this.moderatedBy = moderatedBy; }
    public LocalDateTime getModeratedAt() { return moderatedAt; }
    public void setModeratedAt(LocalDateTime moderatedAt) { this.moderatedAt = moderatedAt; }

    public boolean isPubliclyVisible() {
        return getModerationStatus() != CommentModerationStatus.FLAGGED;
    }
}
