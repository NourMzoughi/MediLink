package com.medilink.forum.service;

import com.medilink.forum.dto.CommentCreateRequest;
import com.medilink.forum.dto.CommentResponse;
import com.medilink.forum.dto.CommentUpdateRequest;
import com.medilink.forum.dto.PageResponse;
import com.medilink.forum.entity.ForumComment;
import com.medilink.forum.entity.ForumPost;
import com.medilink.forum.entity.PostStatus;
import com.medilink.forum.event.CommentAddedEvent;
import com.medilink.forum.exception.BusinessRuleException;
import com.medilink.forum.exception.ForbiddenActionException;
import com.medilink.forum.exception.ResourceNotFoundException;
import com.medilink.forum.mapper.ForumMapper;
import com.medilink.forum.repository.ForumCommentRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@Transactional
public class ForumCommentService {

    private final ForumCommentRepository commentRepository;
    private final ForumPostService postService;
    private final UserValidationService userValidationService;
    private final ApplicationEventPublisher eventPublisher;

    public ForumCommentService(ForumCommentRepository commentRepository,
                               ForumPostService postService,
                               UserValidationService userValidationService,
                               ApplicationEventPublisher eventPublisher) {
        this.commentRepository = commentRepository;
        this.postService = postService;
        this.userValidationService = userValidationService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> findByPost(Long postId, int page, int size) {
        postService.getVisibleEntity(postId);
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.of(commentRepository
                .findByPostIdOrderByCreatedAtAsc(postId, PageRequest.of(Math.max(page, 0), safeSize))
                .map(ForumMapper::toResponse));
    }

    /** Règle : on ne commente qu'une publication PUBLISHED (pas CLOSED, HIDDEN ni DELETED). */
    public CommentResponse create(Long postId, CommentCreateRequest request) {
        ForumPost post = postService.getVisibleEntity(postId);
        if (post.getStatus() != PostStatus.PUBLISHED) {
            throw new BusinessRuleException("Cette publication est fermée : impossible d'ajouter un commentaire");
        }
        userValidationService.assertUserExists(request.authorId());

        ForumComment comment = new ForumComment();
        comment.setPost(post);
        comment.setAuthorId(request.authorId());
        comment.setContent(request.content().trim());
        comment.setCreatedAt(LocalDateTime.now());
        post.getComments().add(comment);

        ForumComment saved = commentRepository.save(comment);
        eventPublisher.publishEvent(new CommentAddedEvent(saved.getId(), post.getId(), post.getAuthorId(),
                saved.getAuthorId(), saved.getCreatedAt()));
        return ForumMapper.toResponse(saved);
    }

    /** Règle : seul l'auteur du commentaire le modifie, et seulement si le post est encore PUBLISHED. */
    public CommentResponse update(Long commentId, Long currentUserId, CommentUpdateRequest request) {
        ForumComment comment = getEntity(commentId);
        assertAuthor(comment, currentUserId);
        if (comment.getPost().getStatus() != PostStatus.PUBLISHED) {
            throw new BusinessRuleException("La publication n'accepte plus de modification de commentaires");
        }
        comment.setContent(request.content().trim());
        comment.setUpdatedAt(LocalDateTime.now());
        return ForumMapper.toResponse(commentRepository.save(comment));
    }

    /** Suppression par l'auteur du commentaire. */
    public void delete(Long commentId, Long currentUserId) {
        ForumComment comment = getEntity(commentId);
        assertAuthor(comment, currentUserId);
        remove(comment);
    }

    /** Suppression par un modérateur (commentaire inapproprié). */
    public void deleteByModerator(Long commentId) {
        remove(getEntity(commentId));
    }

    private void remove(ForumComment comment) {
        comment.getPost().getComments().remove(comment);
        commentRepository.delete(comment);
    }

    private ForumComment getEntity(Long id) {
        return commentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Commentaire", id));
    }

    private static void assertAuthor(ForumComment comment, Long currentUserId) {
        if (currentUserId == null || !currentUserId.equals(comment.getAuthorId())) {
            throw new ForbiddenActionException("Seul l'auteur du commentaire peut effectuer cette action");
        }
    }
}
