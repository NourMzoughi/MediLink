package com.medilink.forum.controller;

import com.medilink.forum.dto.PageResponse;
import com.medilink.forum.dto.PostCreateRequest;
import com.medilink.forum.dto.PostResponse;
import com.medilink.forum.dto.PostUpdateRequest;
import com.medilink.forum.service.ForumPostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import com.medilink.forum.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * En attendant Keycloak (étape 11), l'utilisateur courant est transmis dans l'en-tête X-User-Id.
 */
@RestController
@RequestMapping("/api/forum/posts")
@Tag(name = "Publications", description = "Publications, recherche et gestion par l'auteur")
public class ForumPostController {

    public static final String USER_HEADER = "X-User-Id";

    private final ForumPostService postService;
    private final CurrentUser currentUser;

    public ForumPostController(ForumPostService postService, CurrentUser currentUser) {
        this.postService = postService;
        this.currentUser = currentUser;
    }

    @GetMapping
    @Operation(summary = "Rechercher / lister les publications visibles",
            description = "Filtres facultatifs : q (mot-clé dans titre ou contenu), categoryId, authorId. Paginé.")
    public PageResponse<PostResponse> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long authorId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return postService.search(q, categoryId, authorId, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Détail d'une publication visible")
    public PostResponse findById(@PathVariable Long id) {
        return postService.findVisibleById(id);
    }

    @PostMapping
    @Operation(summary = "Créer une publication")
    public ResponseEntity<PostResponse> create(@Valid @RequestBody PostCreateRequest request) {
        currentUser.assertActsAs(request.authorId());
        return ResponseEntity.status(HttpStatus.CREATED).body(postService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier sa publication")
    public PostResponse update(@PathVariable Long id,
                               @Parameter(description = "Id de l'utilisateur courant")
                               @RequestHeader(USER_HEADER) Long currentUserId,
                               @Valid @RequestBody PostUpdateRequest request) {
        currentUser.assertActsAs(currentUserId);
        return postService.update(id, currentUserId, request);
    }

    @PatchMapping("/{id}/close")
    @Operation(summary = "Fermer sa publication (plus de commentaires)")
    public PostResponse close(@PathVariable Long id, @RequestHeader(USER_HEADER) Long currentUserId) {
        currentUser.assertActsAs(currentUserId);
        return postService.close(id, currentUserId);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer sa publication (suppression logique)")
    public ResponseEntity<Void> delete(@PathVariable Long id, @RequestHeader(USER_HEADER) Long currentUserId) {
        currentUser.assertActsAs(currentUserId);
        postService.delete(id, currentUserId);
        return ResponseEntity.noContent().build();
    }
}
