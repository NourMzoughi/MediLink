package com.medilink.forum.dto;

import com.medilink.forum.entity.CommentModerationStatus;
import com.medilink.forum.moderation.ToxicityLevel;

import java.time.LocalDateTime;
import java.util.List;

/** Commentaire vu par l'administrateur dans la file de modération IA. */
public record ModeratedCommentResponse(
        Long id,
        Long postId,
        String postTitle,
        Long authorId,
        String content,
        LocalDateTime createdAt,
        CommentModerationStatus moderationStatus,
        Integer toxicityScore,
        ToxicityLevel toxicityLevel,
        List<String> toxicityCategories,
        List<String> flaggedTerms,
        String explanation,
        String engine,
        Long moderatedBy,
        LocalDateTime moderatedAt
) {
}
