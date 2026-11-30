package com.medilink.forum.service;

import com.medilink.forum.dto.CommentCreateRequest;
import com.medilink.forum.dto.CommentUpdateRequest;
import com.medilink.forum.entity.ForumComment;
import com.medilink.forum.entity.ForumPost;
import com.medilink.forum.entity.PostStatus;
import com.medilink.forum.exception.BusinessRuleException;
import com.medilink.forum.exception.ForbiddenActionException;
import com.medilink.forum.repository.ForumCommentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ForumCommentServiceTest {

    @Mock ForumCommentRepository commentRepository;
    @Mock ForumPostService postService;
    @Mock UserValidationService userValidationService;
    @Mock ApplicationEventPublisher eventPublisher;
    @InjectMocks ForumCommentService commentService;

    @Test
    void cannotCommentClosedPost() {
        ForumPost post = new ForumPost();
        post.setId(5L);
        post.setAuthorId(10L);
        post.setStatus(PostStatus.CLOSED);
        when(postService.getVisibleEntity(5L)).thenReturn(post);

        assertThatThrownBy(() -> commentService.create(5L, new CommentCreateRequest(11L, "Merci !")))
                .isInstanceOf(BusinessRuleException.class);
        verify(commentRepository, never()).save(any());
    }

    @Test
    void onlyAuthorCanEditComment() {
        ForumPost post = new ForumPost();
        post.setStatus(PostStatus.PUBLISHED);
        ForumComment comment = new ForumComment();
        comment.setId(3L);
        comment.setPost(post);
        comment.setAuthorId(11L);
        when(commentRepository.findById(3L)).thenReturn(Optional.of(comment));

        assertThatThrownBy(() -> commentService.update(3L, 99L, new CommentUpdateRequest("Modifié")))
                .isInstanceOf(ForbiddenActionException.class);
    }
}
