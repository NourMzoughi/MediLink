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
                p.getComments() == null ? 0 : (int) p.getComments().stream().filter(ForumComment::isPubliclyVisible).count()
        );
    }

    /** Message affiché à l'auteur d'un commentaire signalé par la modération IA. */
    public static final String FLAGGED_WARNING = "⚠️ Votre commentaire a été signalé automatiquement par la modération IA "
            + "(propos jugés inappropriés). Il n'est pas visible par les autres membres tant qu'un administrateur "
            + "ne l'a pas validé. Merci de rester respectueux.";

    public static CommentResponse toResponse(ForumComment c) {
        boolean flagged = c.getModerationStatus() == com.medilink.forum.entity.CommentModerationStatus.FLAGGED;
        return new CommentResponse(c.getId(), c.getPost().getId(), c.getAuthorId(), c.getContent(),
                c.getCreatedAt(), c.getUpdatedAt(), c.getModerationStatus(), c.getToxicityScore(), c.getToxicityLevel(),
                split(c.getToxicityCategories()), flagged ? FLAGGED_WARNING : null);
    }

    public static com.medilink.forum.dto.ModeratedCommentResponse toModerated(ForumComment c) {
        return new com.medilink.forum.dto.ModeratedCommentResponse(c.getId(), c.getPost().getId(), c.getPost().getTitle(),
                c.getAuthorId(), c.getContent(), c.getCreatedAt(), c.getModerationStatus(), c.getToxicityScore(),
                c.getToxicityLevel(), split(c.getToxicityCategories()), split(c.getFlaggedTerms()),
                c.getModerationExplanation(), c.getModerationEngine(), c.getModeratedBy(), c.getModeratedAt());
    }

    static java.util.List<String> split(String joined) {
        return joined == null || joined.isBlank() ? java.util.List.of()
                : java.util.Arrays.stream(joined.split("\\|")).map(String::trim).filter(x -> !x.isEmpty()).toList();
    }

    public static ReportResponse toResponse(PostReport r) {
        return new ReportResponse(r.getId(), r.getPost().getId(), r.getPost().getTitle(), r.getReporterId(),
                r.getReason(), r.getStatus(), r.getCreatedAt());
    }
}
