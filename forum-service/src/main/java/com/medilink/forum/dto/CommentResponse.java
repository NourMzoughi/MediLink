package com.medilink.forum.dto;

import java.time.LocalDateTime;

public record CommentResponse(
        Long id,
        Long postId,
        Long authorId,
        String content,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
