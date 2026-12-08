package com.medilink.forum.repository;

import com.medilink.forum.entity.ForumPost;
import com.medilink.forum.entity.PostStatus;
import org.springframework.data.jpa.domain.Specification;

import java.util.Collection;

/**
 * Critères dynamiques pour la recherche de publications.
 * (On utilise des Specifications plutôt qu'une requête JPQL avec ":param is null",
 * qui pose problème avec PostgreSQL quand le paramètre texte est null.)
 */
public final class ForumPostSpecifications {

    private ForumPostSpecifications() {
    }

    /** Mot-clé recherché dans le titre OU le contenu (insensible à la casse). */
    public static Specification<ForumPost> keyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.isBlank()) {
                return null;
            }
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            return cb.or(
                    cb.like(cb.lower(root.get("title")), pattern),
                    cb.like(cb.lower(root.get("content")), pattern)
            );
        };
    }

    public static Specification<ForumPost> category(Long categoryId) {
        return (root, query, cb) -> categoryId == null
                ? null
                : cb.equal(root.get("category").get("id"), categoryId);
    }

    public static Specification<ForumPost> author(Long authorId) {
        return (root, query, cb) -> authorId == null
                ? null
                : cb.equal(root.get("authorId"), authorId);
    }

    public static Specification<ForumPost> statusIn(Collection<PostStatus> statuses) {
        return (root, query, cb) -> statuses == null || statuses.isEmpty()
                ? null
                : root.get("status").in(statuses);
    }
}
