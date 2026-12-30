package com.medilink.forum.dto;

import com.medilink.forum.entity.CommentModerationStatus;
import com.medilink.forum.moderation.ToxicityLevel;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Commentaire. Les champs de modération IA indiquent le niveau de toxicité ; {@code warning} est le message
 * d'avertissement affiché à l'auteur quand son commentaire est signalé (FLAGGED).
 */
public record CommentResponse(
        Long id,
        Long postId,
        Long authorId,
        String content,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        CommentModerationStatus moderationStatus,
        Integer toxicityScore,
        ToxicityLevel toxicityLevel,
        List<String> toxicityCategories,
        String warning
) {
}
