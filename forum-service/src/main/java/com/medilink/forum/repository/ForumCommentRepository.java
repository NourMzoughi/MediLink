package com.medilink.forum.repository;

import com.medilink.forum.entity.CommentModerationStatus;
import com.medilink.forum.entity.ForumComment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ForumCommentRepository extends JpaRepository<ForumComment, Long> {

    Page<ForumComment> findByPostIdOrderByCreatedAtAsc(Long postId, Pageable pageable);

    /**
     * Commentaires visibles par un membre : tous sauf les FLAGGED, à l'exception des siens
     * (l'auteur voit son commentaire signalé avec l'avertissement).
     */
    @Query("""
            select c from ForumComment c
            where c.post.id = :postId
              and (c.moderationStatus is null or c.moderationStatus <> :flagged or c.authorId = :viewerId)
            order by c.createdAt asc
            """)
    Page<ForumComment> findVisibleForPost(@Param("postId") Long postId, @Param("viewerId") Long viewerId,
                                          @Param("flagged") CommentModerationStatus flagged, Pageable pageable);

    /** File de modération IA (statut facultatif), les plus toxiques d'abord. */
    @Query("""
            select c from ForumComment c
            where (:status is null or c.moderationStatus = :status)
              and c.toxicityScore is not null
            order by c.toxicityScore desc, c.createdAt desc
            """)
    Page<ForumComment> findForModeration(@Param("status") CommentModerationStatus status, Pageable pageable);

    long countByPostId(Long postId);

    long countByModerationStatus(CommentModerationStatus status);

    @Query("select c.toxicityLevel, count(c) from ForumComment c where c.toxicityLevel is not null group by c.toxicityLevel")
    List<Object[]> countByToxicityLevel();

    @Query("select c.toxicityCategories from ForumComment c where c.toxicityCategories is not null and c.toxicityCategories <> ''")
    List<String> allToxicityCategories();
}
