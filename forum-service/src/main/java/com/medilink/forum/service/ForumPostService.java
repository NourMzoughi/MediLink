package com.medilink.forum.service;

import com.medilink.forum.dto.PageResponse;
import com.medilink.forum.dto.PostCreateRequest;
import com.medilink.forum.dto.PostResponse;
import com.medilink.forum.dto.PostStatusRequest;
import com.medilink.forum.dto.PostUpdateRequest;
import com.medilink.forum.entity.ForumCategory;
import com.medilink.forum.entity.ForumPost;
import com.medilink.forum.entity.PostStatus;
import com.medilink.forum.event.PostCreatedEvent;
import com.medilink.forum.event.PostStatusChangedEvent;
import com.medilink.forum.exception.BusinessRuleException;
import com.medilink.forum.exception.ForbiddenActionException;
import com.medilink.forum.exception.ResourceNotFoundException;
import com.medilink.forum.mapper.ForumMapper;
import com.medilink.forum.repository.ForumPostRepository;
import com.medilink.forum.repository.ForumPostSpecifications;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

@Service
@Transactional
public class ForumPostService {

    /** Statuts visibles par le public. */
    public static final Set<PostStatus> PUBLIC_STATUSES = EnumSet.of(PostStatus.PUBLISHED, PostStatus.CLOSED);

    private static final int MAX_PAGE_SIZE = 100;

    private final ForumPostRepository postRepository;
    private final ForumCategoryService categoryService;
    private final UserValidationService userValidationService;
    private final ApplicationEventPublisher eventPublisher;

    public ForumPostService(ForumPostRepository postRepository,
                            ForumCategoryService categoryService,
                            UserValidationService userValidationService,
                            ApplicationEventPublisher eventPublisher) {
        this.postRepository = postRepository;
        this.categoryService = categoryService;
        this.userValidationService = userValidationService;
        this.eventPublisher = eventPublisher;
    }

    // ------------------------------------------------------------------ lecture / recherche

    /**
     * Recherche publique : mot-clé (titre ou contenu), catégorie, auteur.
     * Seuls les posts PUBLISHED et CLOSED sont renvoyés.
     */
    @Transactional(readOnly = true)
    public PageResponse<PostResponse> search(String keyword, Long categoryId, Long authorId, int page, int size) {
        return searchWithStatuses(keyword, categoryId, authorId, PUBLIC_STATUSES, page, size);
    }

    /** Recherche modération : peut filtrer sur n'importe quel statut (HIDDEN, DELETED...). */
    @Transactional(readOnly = true)
    public PageResponse<PostResponse> searchForModeration(String keyword, Long categoryId, Long authorId,
                                                          PostStatus status, int page, int size) {
        Set<PostStatus> statuses = status == null ? EnumSet.allOf(PostStatus.class) : EnumSet.of(status);
        return searchWithStatuses(keyword, categoryId, authorId, statuses, page, size);
    }

    private PageResponse<PostResponse> searchWithStatuses(String keyword, Long categoryId, Long authorId,
                                                          Set<PostStatus> statuses, int page, int size) {
        Specification<ForumPost> spec = Specification.allOf(
                ForumPostSpecifications.keyword(keyword),
                ForumPostSpecifications.category(categoryId),
                ForumPostSpecifications.author(authorId),
                ForumPostSpecifications.statusIn(statuses)
        );
        Page<ForumPost> result = postRepository.findAll(spec, pageable(page, size));
        return PageResponse.of(result.map(ForumMapper::toResponse));
    }

    @Transactional(readOnly = true)
    public PostResponse findVisibleById(Long id) {
        return ForumMapper.toResponse(getVisibleEntity(id));
    }

    // ------------------------------------------------------------------ écriture (auteur)

    public PostResponse create(PostCreateRequest request) {
        ForumCategory category = categoryService.getEntity(request.categoryId());
        userValidationService.assertUserExists(request.authorId());
        return ForumMapper.toResponse(persistNewPost(category, request.authorId(), request.title(), request.content()));
    }

    /**
     * Création par le système (ex. événement de santé republié depuis le service Événement & Volontariat).
     * Pas de vérification OpenFeign de l'auteur : l'identifiant vient d'un autre microservice de confiance.
     */
    public ForumPost createSystemPost(ForumCategory category, Long authorId, String title, String content) {
        return persistNewPost(category, authorId, title, content);
    }

    private ForumPost persistNewPost(ForumCategory category, Long authorId, String title, String content) {
        ForumPost post = new ForumPost();
        post.setCategory(category);
        post.setAuthorId(authorId);
        post.setTitle(title.trim());
        post.setContent(content.trim());
        post.setStatus(PostStatus.PUBLISHED);
        post.setCreatedAt(LocalDateTime.now());

        ForumPost saved = postRepository.save(post);
        eventPublisher.publishEvent(new PostCreatedEvent(saved.getId(), category.getId(), category.getName(),
                saved.getAuthorId(), saved.getTitle(), saved.getCreatedAt()));
        return saved;
    }

    /** Règles : seul l'auteur modifie ; un post masqué ou supprimé n'est plus modifiable. */
    public PostResponse update(Long id, Long currentUserId, PostUpdateRequest request) {
        ForumPost post = getEntity(id);
        assertAuthor(post, currentUserId);
        if (!PUBLIC_STATUSES.contains(post.getStatus())) {
            throw new BusinessRuleException("Une publication au statut " + post.getStatus() + " ne peut pas être modifiée");
        }
        if (request.categoryId() != null && !request.categoryId().equals(post.getCategory().getId())) {
            post.setCategory(categoryService.getEntity(request.categoryId()));
        }
        post.setTitle(request.title().trim());
        post.setContent(request.content().trim());
        return ForumMapper.toResponse(postRepository.save(post));
    }

    /** L'auteur ferme son sujet : il reste visible mais n'accepte plus de commentaires. */
    public PostResponse close(Long id, Long currentUserId) {
        ForumPost post = getEntity(id);
        assertAuthor(post, currentUserId);
        if (post.getStatus() != PostStatus.PUBLISHED) {
            throw new BusinessRuleException("Seule une publication PUBLISHED peut être fermée");
        }
        return ForumMapper.toResponse(changeStatus(post, PostStatus.CLOSED, "Fermé par l'auteur"));
    }

    /** Suppression logique par l'auteur (statut DELETED). */
    public void delete(Long id, Long currentUserId) {
        ForumPost post = getEntity(id);
        assertAuthor(post, currentUserId);
        if (post.getStatus() == PostStatus.DELETED) {
            throw new ResourceNotFoundException("Publication", id);
        }
        changeStatus(post, PostStatus.DELETED, "Supprimé par l'auteur");
    }

    // ------------------------------------------------------------------ modération

    /** Règle : DELETED est un état final, il ne peut plus changer. */
    public PostResponse changeStatusByModerator(Long id, PostStatusRequest request) {
        ForumPost post = getEntity(id);
        if (post.getStatus() == PostStatus.DELETED) {
            throw new BusinessRuleException("Une publication supprimée ne peut plus changer de statut");
        }
        if (post.getStatus() == request.status()) {
            throw new BusinessRuleException("La publication est déjà au statut " + request.status());
        }
        String reason = request.reason() == null || request.reason().isBlank() ? "Décision de modération" : request.reason();
        return ForumMapper.toResponse(changeStatus(post, request.status(), reason));
    }

    /** Utilisé aussi par PostReportService (masquage automatique / signalement accepté). */
    ForumPost changeStatus(ForumPost post, PostStatus newStatus, String reason) {
        PostStatus old = post.getStatus();
        post.setStatus(newStatus);
        ForumPost saved = postRepository.save(post);
        eventPublisher.publishEvent(new PostStatusChangedEvent(saved.getId(), saved.getAuthorId(), old, newStatus,
                reason, LocalDateTime.now()));
        return saved;
    }

    // ------------------------------------------------------------------ utilitaires

    ForumPost getEntity(Long id) {
        return postRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Publication", id));
    }

    /** Un post HIDDEN ou DELETED est considéré comme introuvable pour le public. */
    ForumPost getVisibleEntity(Long id) {
        ForumPost post = getEntity(id);
        if (!PUBLIC_STATUSES.contains(post.getStatus())) {
            throw new ResourceNotFoundException("Publication", id);
        }
        return post;
    }

    private static void assertAuthor(ForumPost post, Long currentUserId) {
        if (currentUserId == null || !currentUserId.equals(post.getAuthorId())) {
            throw new ForbiddenActionException("Seul l'auteur de la publication peut effectuer cette action");
        }
    }

    static Pageable pageable(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        return PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));
    }
}
