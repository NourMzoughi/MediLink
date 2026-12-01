package com.medilink.forum.service;

import com.medilink.forum.config.ForumProperties;
import com.medilink.forum.dto.PageResponse;
import com.medilink.forum.dto.ReportCreateRequest;
import com.medilink.forum.dto.ReportDecisionRequest;
import com.medilink.forum.dto.ReportResponse;
import com.medilink.forum.entity.ForumPost;
import com.medilink.forum.entity.PostReport;
import com.medilink.forum.entity.PostStatus;
import com.medilink.forum.entity.ReportStatus;
import com.medilink.forum.event.PostReportedEvent;
import com.medilink.forum.exception.BusinessRuleException;
import com.medilink.forum.exception.DuplicateResourceException;
import com.medilink.forum.exception.ResourceNotFoundException;
import com.medilink.forum.mapper.ForumMapper;
import com.medilink.forum.repository.PostReportRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@Transactional
public class PostReportService {

    private final PostReportRepository reportRepository;
    private final ForumPostService postService;
    private final UserValidationService userValidationService;
    private final ApplicationEventPublisher eventPublisher;
    private final ForumProperties properties;

    public PostReportService(PostReportRepository reportRepository,
                             ForumPostService postService,
                             UserValidationService userValidationService,
                             ApplicationEventPublisher eventPublisher,
                             ForumProperties properties) {
        this.reportRepository = reportRepository;
        this.postService = postService;
        this.userValidationService = userValidationService;
        this.eventPublisher = eventPublisher;
        this.properties = properties;
    }

    /**
     * Règles :
     * - la publication doit être visible (PUBLISHED / CLOSED) ;
     * - on ne signale pas sa propre publication ;
     * - un utilisateur ne signale une publication qu'une seule fois ;
     * - à partir de N signalements en attente, la publication est masquée automatiquement (HIDDEN).
     */
    public ReportResponse create(Long postId, ReportCreateRequest request) {
        ForumPost post = postService.getVisibleEntity(postId);
        if (post.getAuthorId().equals(request.reporterId())) {
            throw new BusinessRuleException("Vous ne pouvez pas signaler votre propre publication");
        }
        if (reportRepository.existsByPostIdAndReporterId(postId, request.reporterId())) {
            throw new DuplicateResourceException("Vous avez déjà signalé cette publication");
        }
        userValidationService.assertUserExists(request.reporterId());

        PostReport report = new PostReport();
        report.setPost(post);
        report.setReporterId(request.reporterId());
        report.setReason(request.reason().trim());
        report.setStatus(ReportStatus.PENDING);
        report.setCreatedAt(LocalDateTime.now());
        PostReport saved = reportRepository.save(report);

        long pending = reportRepository.countByPostIdAndStatus(postId, ReportStatus.PENDING);
        eventPublisher.publishEvent(new PostReportedEvent(saved.getId(), postId, saved.getReporterId(),
                saved.getReason(), pending, saved.getCreatedAt()));

        int threshold = properties.getModeration().getAutoHideThreshold();
        if (threshold > 0 && pending >= threshold && post.getStatus() != PostStatus.HIDDEN) {
            postService.changeStatus(post, PostStatus.HIDDEN,
                    "Masquage automatique : " + pending + " signalements en attente");
        }
        return ForumMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReportResponse> findAll(ReportStatus status, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.ASC, "createdAt"));
        return PageResponse.of((status == null
                ? reportRepository.findAll(pageable)
                : reportRepository.findByStatus(status, pageable))
                .map(ForumMapper::toResponse));
    }

    @Transactional(readOnly = true)
    public PageResponse<ReportResponse> findByPost(Long postId, int page, int size) {
        postService.getEntity(postId);
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.ASC, "createdAt"));
        return PageResponse.of(reportRepository.findByPostId(postId, pageable).map(ForumMapper::toResponse));
    }

    /**
     * Décision du modérateur :
     * - ACCEPTED : la publication est masquée et tous ses signalements en attente sont acceptés ;
     * - REJECTED : seul ce signalement est rejeté (pour réafficher un post masqué automatiquement,
     *   le modérateur utilise PATCH /api/forum/moderation/posts/{id}/status).
     */
    public ReportResponse decide(Long reportId, ReportDecisionRequest request) {
        PostReport report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Signalement", reportId));
        if (report.getStatus() != ReportStatus.PENDING) {
            throw new BusinessRuleException("Ce signalement a déjà été traité (" + report.getStatus() + ")");
        }
        if (request.status() == ReportStatus.PENDING) {
            throw new BusinessRuleException("La décision doit être ACCEPTED ou REJECTED");
        }

        if (request.status() == ReportStatus.ACCEPTED) {
            ForumPost post = report.getPost();
            for (PostReport r : reportRepository.findByPostIdAndStatus(post.getId(), ReportStatus.PENDING)) {
                r.setStatus(ReportStatus.ACCEPTED);
            }
            report.setStatus(ReportStatus.ACCEPTED);
            if (post.getStatus() != PostStatus.HIDDEN && post.getStatus() != PostStatus.DELETED) {
                postService.changeStatus(post, PostStatus.HIDDEN, "Signalement accepté : " + report.getReason());
            }
        } else {
            report.setStatus(ReportStatus.REJECTED);
        }
        return ForumMapper.toResponse(reportRepository.save(report));
    }
}
