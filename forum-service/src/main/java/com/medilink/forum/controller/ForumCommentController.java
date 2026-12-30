package com.medilink.forum.controller;

import com.medilink.forum.dto.CommentCreateRequest;
import com.medilink.forum.dto.CommentResponse;
import com.medilink.forum.dto.CommentUpdateRequest;
import com.medilink.forum.dto.PageResponse;
import com.medilink.forum.service.ForumCommentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import com.medilink.forum.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.medilink.forum.controller.ForumPostController.USER_HEADER;

@RestController
@RequestMapping("/api/forum")
@Tag(name = "Commentaires", description = "Commentaires sur les publications")
public class ForumCommentController {

    private final ForumCommentService commentService;
    private final CurrentUser currentUser;

    public ForumCommentController(ForumCommentService commentService, CurrentUser currentUser) {
        this.commentService = commentService;
        this.currentUser = currentUser;
    }

    @GetMapping("/posts/{postId}/comments")
    @Operation(summary = "Lister les commentaires d'une publication")
    public PageResponse<CommentResponse> findByPost(@PathVariable Long postId,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size) {
        return commentService.findByPost(postId, page, size);
    }

    @PostMapping("/posts/{postId}/comments")
    @Operation(summary = "Commenter une publication")
    public ResponseEntity<CommentResponse> create(@PathVariable Long postId,
                                                  @Valid @RequestBody CommentCreateRequest request) {
        currentUser.assertActsAs(request.authorId());
        return ResponseEntity.status(HttpStatus.CREATED).body(commentService.create(postId, request));
    }

    @PutMapping("/comments/{id}")
    @Operation(summary = "Modifier son commentaire")
    public CommentResponse update(@PathVariable Long id,
                                  @RequestHeader(USER_HEADER) Long currentUserId,
                                  @Valid @RequestBody CommentUpdateRequest request) {
        currentUser.assertActsAs(currentUserId);
        return commentService.update(id, currentUserId, request);
    }

    @DeleteMapping("/comments/{id}")
    @Operation(summary = "Supprimer son commentaire")
    public ResponseEntity<Void> delete(@PathVariable Long id, @RequestHeader(USER_HEADER) Long currentUserId) {
        currentUser.assertActsAs(currentUserId);
        commentService.delete(id, currentUserId);
        return ResponseEntity.noContent().build();
    }
}
