package com.medilink.forum.repository;

import com.medilink.forum.entity.ForumPost;
import com.medilink.forum.entity.PostStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Collection;

@Repository
public interface ForumPostRepository extends JpaRepository<ForumPost, Long>, JpaSpecificationExecutor<ForumPost> {

    Page<ForumPost> findByCategoryIdAndStatusIn(Long categoryId, Collection<PostStatus> statuses, Pageable pageable);

    Page<ForumPost> findByAuthorIdAndStatusIn(Long authorId, Collection<PostStatus> statuses, Pageable pageable);

    long countByCategoryId(Long categoryId);

    long countByCategoryIdAndStatusNot(Long categoryId, PostStatus status);
}
