package com.medilink.forum.mapper;

import com.medilink.forum.dto.CategoryResponse;
import com.medilink.forum.dto.CommentResponse;
import com.medilink.forum.dto.PostResponse;
import com.medilink.forum.dto.ReportResponse;
import com.medilink.forum.entity.ForumCategory;
import com.medilink.forum.entity.ForumComment;
import com.medilink.forum.entity.ForumPost;
import com.medilink.forum.entity.PostReport;

/** Conversion entité -> DTO (appelée à l'intérieur des transactions des services). */
public final class ForumMapper {

    private ForumMapper() {
    }

    public static CategoryResponse toResponse(ForumCategory c, long postCount) {
        return new CategoryResponse(c.getId(), c.getName(), c.getDescription(), postCount);
    }

    public static PostResponse toResponse(ForumPost p) {
        return new PostResponse(
                p.getId(),
                p.getCategory().getId(),
                p.getCategory().getName(),
                p.getAuthorId(),
                p.getTitle(),
                p.getContent(),
                p.getCreatedAt(),
                p.getStatus(),
                p.getComments() == null ? 0 : p.getComments().size()
        );
    }

    public static CommentResponse toResponse(ForumComment c) {
        return new CommentResponse(c.getId(), c.getPost().getId(), c.getAuthorId(), c.getContent(),
                c.getCreatedAt(), c.getUpdatedAt());
    }

    public static ReportResponse toResponse(PostReport r) {
        return new ReportResponse(r.getId(), r.getPost().getId(), r.getPost().getTitle(), r.getReporterId(),
                r.getReason(), r.getStatus(), r.getCreatedAt());
    }
}
