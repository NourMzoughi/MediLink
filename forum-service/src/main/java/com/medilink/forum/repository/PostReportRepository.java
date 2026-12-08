package com.medilink.forum.repository;

import com.medilink.forum.entity.PostReport;
import com.medilink.forum.entity.ReportStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PostReportRepository extends JpaRepository<PostReport, Long> {

    boolean existsByPostIdAndReporterId(Long postId, Long reporterId);

    long countByPostIdAndStatus(Long postId, ReportStatus status);

    List<PostReport> findByPostIdAndStatus(Long postId, ReportStatus status);

    Page<PostReport> findByStatus(ReportStatus status, Pageable pageable);

    Page<PostReport> findByPostId(Long postId, Pageable pageable);
}
