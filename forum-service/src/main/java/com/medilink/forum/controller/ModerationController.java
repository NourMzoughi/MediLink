package com.medilink.forum.controller;

import com.medilink.forum.dto.PageResponse;
import com.medilink.forum.dto.PostResponse;
import com.medilink.forum.dto.PostStatusRequest;
import com.medilink.forum.dto.ReportDecisionRequest;
import com.medilink.forum.dto.ReportResponse;
import com.medilink.forum.entity.PostStatus;
import com.medilink.forum.entity.ReportStatus;
import com.medilink.forum.service.ForumCommentService;
import com.medilink.forum.service.ForumPostService;
import com.medilink.forum.service.PostReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Espace modération. À l'étape 11 (Keycloak + JWT), ces routes seront réservées au rôle MODERATOR/ADMIN.
 */
@RestController
@RequestMapping("/api/forum/moderation")
@Tag(name = "Modération", description = "Traitement des signalements et des publications")
public class ModerationController {

    private final PostReportService reportService;
    private final ForumPostService postService;
    private final ForumCommentService commentService;

    public ModerationController(PostReportService reportService, ForumPostService postService,
                                ForumCommentService commentService) {
        this.reportService = reportService;
        this.postService = postService;
        this.commentService = commentService;
    }

    @GetMapping("/reports")
    @Operation(summary = "Lister les signalements (filtre facultatif par statut)")
    public PageResponse<ReportResponse> reports(@RequestParam(required = false) ReportStatus status,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return reportService.findAll(status, page, size);
    }

    @GetMapping("/posts/{postId}/reports")
    @Operation(summary = "Signalements d'une publication")
    public PageResponse<ReportResponse> reportsOfPost(@PathVariable Long postId,
                                                      @RequestParam(defaultValue = "0") int page,
                                                      @RequestParam(defaultValue = "20") int size) {
        return reportService.findByPost(postId, page, size);
    }

    @PatchMapping("/reports/{id}")
    @Operation(summary = "Accepter ou rejeter un signalement")
    public ReportResponse decide(@PathVariable Long id, @Valid @RequestBody ReportDecisionRequest request) {
        return reportService.decide(id, request);
    }

    @GetMapping("/posts")
    @Operation(summary = "Rechercher toutes les publications, y compris HIDDEN/DELETED")
    public PageResponse<PostResponse> posts(@RequestParam(required = false) String q,
                                            @RequestParam(required = false) Long categoryId,
                                            @RequestParam(required = false) Long authorId,
                                            @RequestParam(required = false) PostStatus status,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "10") int size) {
        return postService.searchForModeration(q, categoryId, authorId, status, page, size);
    }

    @PatchMapping("/posts/{id}/status")
    @Operation(summary = "Changer le statut d'une publication (HIDDEN, PUBLISHED, CLOSED, DELETED)")
    public PostResponse changeStatus(@PathVariable Long id, @Valid @RequestBody PostStatusRequest request) {
        return postService.changeStatusByModerator(id, request);
    }

    @DeleteMapping("/comments/{id}")
    @Operation(summary = "Supprimer un commentaire inapproprié")
    public ResponseEntity<Void> deleteComment(@PathVariable Long id) {
        commentService.deleteByModerator(id);
        return ResponseEntity.noContent().build();
    }
}
