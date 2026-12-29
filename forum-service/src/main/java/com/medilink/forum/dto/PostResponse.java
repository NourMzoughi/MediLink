package com.medilink.forum.dto;

import com.medilink.forum.entity.PostStatus;

import java.time.LocalDateTime;

public record PostResponse(
        Long id,
        Long categoryId,
        String categoryName,
        Long authorId,
        String title,
        String content,
        LocalDateTime createdAt,
        PostStatus status,
        long commentCount
) {
}
