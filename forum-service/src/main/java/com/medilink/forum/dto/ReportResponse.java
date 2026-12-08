package com.medilink.forum.dto;

import com.medilink.forum.entity.ReportStatus;

import java.time.LocalDateTime;

public record ReportResponse(
        Long id,
        Long postId,
        String postTitle,
        Long reporterId,
        String reason,
        ReportStatus status,
        LocalDateTime createdAt
) {
}
