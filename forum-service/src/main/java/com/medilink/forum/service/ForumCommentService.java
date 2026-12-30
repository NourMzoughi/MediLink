package com.medilink.forum.service;

import com.medilink.forum.dto.ModeratedCommentResponse;
import com.medilink.forum.dto.ModerationStatsResponse;
import com.medilink.forum.entity.CommentModerationStatus;
import com.medilink.forum.event.CommentFlaggedEvent;
import com.medilink.forum.event.CommentModeratedEvent;
import com.medilink.forum.moderation.ToxicityAnalysis;
import com.medilink.forum.moderation.ToxicityAnalyzer;
import com.medilink.forum.moderation.ToxicityLevel;
import com.medilink.forum.security.CurrentUser;
import java.util.LinkedHashMap;
import java.util.Map;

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
    private final ToxicityAnalyzer toxicityAnalyzer;
    private final CurrentUser currentUser;

    public ForumCommentService(ForumCommentRepository commentRepository,
                               ForumPostService postService,
                               UserValidationService userValidationService,
                               ApplicationEventPublisher eventPublisher,
                               ToxicityAnalyzer toxicityAnalyzer,
                               CurrentUser currentUser) {
        this.commentRepository = commentRepository;
        this.postService = postService;
        this.userValidationService = userValidationService;
        this.eventPublisher = eventPublisher;
        this.toxicityAnalyzer = toxicityAnalyzer;
        this.currentUser = currentUser;
    }

    /**
     * Commentaires d'une publication. Les commentaires signalés (FLAGGED) par la modération IA ne sont visibles
     * que par leur auteur (avec l'avertissement) et par les administrateurs / modérateurs.
     */
    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> findByPost(Long postId, int page, int size) {
        postService.getVisibleEntity(postId);
        int safeSize = Math.min(Math.max(size, 1), 100);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize);
        if (currentUser.isStaff()) {
            return PageResponse.of(commentRepository.findByPostIdOrderByCreatedAtAsc(postId, pageable).map(ForumMapper::toResponse));
        }
        Long viewer = currentUser.currentProfileIdOrNull();
        return PageResponse.of(commentRepository
                .findVisibleForPost(postId, viewer == null ? -1L : viewer, CommentModerationStatus.FLAGGED, pageable)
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
        // modération IA automatique : NLP + modèle ML (+ IA générative si configurée)
        applyModeration(comment, toxicityAnalyzer.analyze(comment.getContent()));
        post.getComments().add(comment);

        ForumComment saved = commentRepository.save(comment);
        if (saved.getModerationStatus() == CommentModerationStatus.FLAGGED) {
            publishFlagged(saved);           // les administrateurs sont prévenus ; pas de notification de réponse
        } else {
            eventPublisher.publishEvent(new CommentAddedEvent(saved.getId(), post.getId(), post.getAuthorId(),
                    saved.getAuthorId(), saved.getCreatedAt()));
        }
        return ForumMapper.toResponse(saved);
    }

    /** Applique le résultat de l'analyse : score, niveau, catégories ; FLAGGED si inapproprié. */
    private static void applyModeration(ForumComment c, ToxicityAnalysis a) {
        c.setToxicityScore(a.score());
        c.setToxicityLevel(a.level());
        c.setToxicityCategories(truncate(String.join(" | ", a.categories()), 300));
        c.setFlaggedTerms(truncate(String.join(" | ", a.terms()), 300));
        c.setModerationExplanation(truncate(a.explanation(), 1000));
        c.setModerationEngine(a.engine());
        c.setModerationStatus(a.flagged() ? CommentModerationStatus.FLAGGED : CommentModerationStatus.VISIBLE);
        c.setModeratedBy(null);
        c.setModeratedAt(null);
    }

    private static String truncate(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    private void publishFlagged(ForumComment c) {
        eventPublisher.publishEvent(new CommentFlaggedEvent(c.getId(), c.getPost().getId(), c.getAuthorId(),
                c.getToxicityScore() == null ? 0 : c.getToxicityScore(),
                c.getToxicityLevel() == null ? null : c.getToxicityLevel().name(), c.getToxicityCategories()));
    }

    // ------------------------------------------------------------ modération (administrateur)

    @Transactional(readOnly = true)
    public PageResponse<ModeratedCommentResponse> moderationQueue(CommentModerationStatus status, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.of(commentRepository.findForModeration(status, PageRequest.of(Math.max(page, 0), safeSize))
                .map(ForumMapper::toModerated));
    }

    /** L'administrateur valide un commentaire signalé : il devient visible et l'auteur est notifié. */
    public ModeratedCommentResponse approve(Long commentId) {
        ForumComment c = getEntity(commentId);
        if (c.getModerationStatus() != CommentModerationStatus.FLAGGED) {
            throw new BusinessRuleException("Seul un commentaire signalé (FLAGGED) peut être validé");
        }
        c.setModerationStatus(CommentModerationStatus.APPROVED);
        c.setModeratedBy(currentUser.currentProfileIdOrNull());
        c.setModeratedAt(LocalDateTime.now());
        ForumComment saved = commentRepository.save(c);
        ForumPost post = saved.getPost();
        eventPublisher.publishEvent(new CommentModeratedEvent(saved.getId(), post.getId(), saved.getAuthorId(), "APPROVED", null));
        // le commentaire devient visible : l'auteur de la discussion reçoit enfin la notification de réponse
        eventPublisher.publishEvent(new CommentAddedEvent(saved.getId(), post.getId(), post.getAuthorId(),
                saved.getAuthorId(), saved.getCreatedAt()));
        return ForumMapper.toModerated(saved);
    }

    /** Statistiques de la modération IA et qualité du modèle ML. */
    @Transactional(readOnly = true)
    public ModerationStatsResponse moderationStats() {
        Map<String, Long> byLevel = new LinkedHashMap<>();
        for (ToxicityLevel l : ToxicityLevel.values()) byLevel.put(l.name(), 0L);
        for (Object[] row : commentRepository.countByToxicityLevel()) {
            byLevel.put(((ToxicityLevel) row[0]).name(), (Long) row[1]);
        }
        Map<String, Long> byCategory = new LinkedHashMap<>();
        for (String joined : commentRepository.allToxicityCategories()) {
            for (String cat : joined.split("\\|")) {
                if (!cat.isBlank()) byCategory.merge(cat.trim(), 1L, Long::sum);
            }
        }
        long flagged = commentRepository.countByModerationStatus(CommentModerationStatus.FLAGGED);
        long approved = commentRepository.countByModerationStatus(CommentModerationStatus.APPROVED);
        long total = commentRepository.count();
        var m = toxicityAnalyzer.metrics();
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("algorithme", "Bayésien naïf multinomial (n-grammes de mots et de caractères 3-5)");
        model.put("exemples", m.samples());
        model.put("exemplesToxiques", m.toxicSamples());
        model.put("vocabulaire", m.vocabulary());
        model.put("validationCroisee", m.folds() + " plis");
        model.put("accuracy", m.accuracy());
        model.put("precision", m.precision());
        model.put("recall", m.recall());
        model.put("f1", m.f1());
        return new ModerationStatsResponse(total, flagged, approved, total - flagged - approved, byLevel, byCategory,
                toxicityAnalyzer.flagThreshold(), toxicityAnalyzer.llmAvailable(), model);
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
        boolean wasFlagged = comment.getModerationStatus() == CommentModerationStatus.FLAGGED;
        applyModeration(comment, toxicityAnalyzer.analyze(comment.getContent()));   // nouveau texte, nouvelle analyse
        ForumComment saved = commentRepository.save(comment);
        if (saved.getModerationStatus() == CommentModerationStatus.FLAGGED && !wasFlagged) {
            publishFlagged(saved);
        }
        return ForumMapper.toResponse(saved);
    }

    /** Suppression par l'auteur du commentaire. */
    public void delete(Long commentId, Long currentUserId) {
        ForumComment comment = getEntity(commentId);
        assertAuthor(comment, currentUserId);
        remove(comment);
    }

    /** Suppression par un administrateur / modérateur (commentaire inapproprié) : l'auteur est notifié. */
    public void deleteByModerator(Long commentId) {
        deleteByModerator(commentId, null);
    }

    public void deleteByModerator(Long commentId, String reason) {
        ForumComment c = getEntity(commentId);
        Long postId = c.getPost().getId();
        Long authorId = c.getAuthorId();
        String why = reason != null && !reason.isBlank() ? reason.trim()
                : c.getToxicityCategories() != null && !c.getToxicityCategories().isBlank() ? c.getToxicityCategories() : null;
        remove(c);
        eventPublisher.publishEvent(new CommentModeratedEvent(commentId, postId, authorId, "DELETED", why));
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
