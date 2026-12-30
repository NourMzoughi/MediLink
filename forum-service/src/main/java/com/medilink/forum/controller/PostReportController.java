package com.medilink.forum.controller;

import com.medilink.forum.dto.ReportCreateRequest;
import com.medilink.forum.dto.ReportResponse;
import com.medilink.forum.service.PostReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import com.medilink.forum.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/forum/posts/{postId}/reports")
@Tag(name = "Signalements", description = "Signaler une publication")
public class PostReportController {

    private final PostReportService reportService;
    private final CurrentUser currentUser;

    public PostReportController(PostReportService reportService, CurrentUser currentUser) {
        this.reportService = reportService;
        this.currentUser = currentUser;
    }

    @PostMapping
    @Operation(summary = "Signaler une publication")
    public ResponseEntity<ReportResponse> create(@PathVariable Long postId,
                                                 @Valid @RequestBody ReportCreateRequest request) {
        currentUser.assertActsAs(request.reporterId());
        return ResponseEntity.status(HttpStatus.CREATED).body(reportService.create(postId, request));
    }
}
