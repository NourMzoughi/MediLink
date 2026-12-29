package com.medilink.forum.service;

import com.medilink.forum.config.ForumProperties;
import com.medilink.forum.dto.ReportCreateRequest;
import com.medilink.forum.dto.ReportDecisionRequest;
import com.medilink.forum.entity.ForumCategory;
import com.medilink.forum.entity.ForumPost;
import com.medilink.forum.entity.PostReport;
import com.medilink.forum.entity.PostStatus;
import com.medilink.forum.entity.ReportStatus;
import com.medilink.forum.exception.BusinessRuleException;
import com.medilink.forum.exception.DuplicateResourceException;
import com.medilink.forum.repository.PostReportRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PostReportServiceTest {

    @Mock PostReportRepository reportRepository;
    @Mock ForumPostService postService;
    @Mock UserValidationService userValidationService;
    @Mock ApplicationEventPublisher eventPublisher;
    @Spy ForumProperties properties = new ForumProperties();

    @InjectMocks PostReportService reportService;

    private ForumPost post;

    @BeforeEach
    void setUp() {
        ForumCategory category = new ForumCategory("Nutrition", null);
        category.setId(1L);
        post = new ForumPost();
        post.setId(5L);
        post.setCategory(category);
        post.setAuthorId(10L);
        post.setTitle("Combien d'eau par jour ?");
        post.setStatus(PostStatus.PUBLISHED);
    }

    @Test
    void cannotReportOwnPost() {
        when(postService.getVisibleEntity(5L)).thenReturn(post);

        assertThatThrownBy(() -> reportService.create(5L, new ReportCreateRequest(10L, "Contenu faux")))
                .isInstanceOf(BusinessRuleException.class);
        verify(reportRepository, never()).save(any());
    }

    @Test
    void cannotReportTwice() {
        when(postService.getVisibleEntity(5L)).thenReturn(post);
        when(reportRepository.existsByPostIdAndReporterId(5L, 20L)).thenReturn(true);

        assertThatThrownBy(() -> reportService.create(5L, new ReportCreateRequest(20L, "Contenu faux")))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void postIsHiddenWhenThresholdReached() {
        when(postService.getVisibleEntity(5L)).thenReturn(post);
        when(reportRepository.existsByPostIdAndReporterId(5L, 20L)).thenReturn(false);
        when(reportRepository.save(any(PostReport.class))).thenAnswer(inv -> inv.getArgument(0));
        when(reportRepository.countByPostIdAndStatus(5L, ReportStatus.PENDING)).thenReturn(3L);

        var response = reportService.create(5L, new ReportCreateRequest(20L, "Conseil dangereux"));

        assertThat(response.status()).isEqualTo(ReportStatus.PENDING);
        verify(postService).changeStatus(eq(post), eq(PostStatus.HIDDEN), anyString());
    }

    @Test
    void postStaysVisibleBelowThreshold() {
        when(postService.getVisibleEntity(5L)).thenReturn(post);
        when(reportRepository.existsByPostIdAndReporterId(5L, 20L)).thenReturn(false);
        when(reportRepository.save(any(PostReport.class))).thenAnswer(inv -> inv.getArgument(0));
        when(reportRepository.countByPostIdAndStatus(5L, ReportStatus.PENDING)).thenReturn(1L);

        reportService.create(5L, new ReportCreateRequest(20L, "Conseil dangereux"));

        verify(postService, never()).changeStatus(any(), any(), anyString());
    }

    @Test
    void acceptingReportHidesPostAndClosesOtherPendingReports() {
        PostReport report = report(1L, 20L);
        PostReport other = report(2L, 21L);
        when(reportRepository.findById(1L)).thenReturn(Optional.of(report));
        when(reportRepository.findByPostIdAndStatus(5L, ReportStatus.PENDING)).thenReturn(List.of(report, other));
        when(reportRepository.save(any(PostReport.class))).thenAnswer(inv -> inv.getArgument(0));

        var response = reportService.decide(1L, new ReportDecisionRequest(ReportStatus.ACCEPTED));

        assertThat(response.status()).isEqualTo(ReportStatus.ACCEPTED);
        assertThat(other.getStatus()).isEqualTo(ReportStatus.ACCEPTED);
        verify(postService).changeStatus(eq(post), eq(PostStatus.HIDDEN), anyString());
    }

    @Test
    void alreadyProcessedReportCannotBeDecidedAgain() {
        PostReport report = report(1L, 20L);
        report.setStatus(ReportStatus.REJECTED);
        when(reportRepository.findById(1L)).thenReturn(Optional.of(report));

        assertThatThrownBy(() -> reportService.decide(1L, new ReportDecisionRequest(ReportStatus.ACCEPTED)))
                .isInstanceOf(BusinessRuleException.class);
    }

    private PostReport report(Long id, Long reporterId) {
        PostReport r = new PostReport();
        r.setId(id);
        r.setPost(post);
        r.setReporterId(reporterId);
        r.setReason("Conseil dangereux");
        r.setStatus(ReportStatus.PENDING);
        return r;
    }
}
