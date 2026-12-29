package com.medilink.forum.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.medilink.forum.entity.PostStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ForumIntegrationMapperTest {

    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule());

    @Test
    void postCreatedMatchesTheContractExpectedByEventVolunteer() throws Exception {
        List<ForumIntegrationEvent> out = ForumIntegrationMapper.toIntegrationEvents(
                new PostCreatedEvent(101L, 5L, "Don de sang", 15L, "Campagne de don de sang", LocalDateTime.now()));

        assertThat(out).hasSize(1);
        ForumIntegrationEvent e = out.get(0);
        assertThat(e.routingKey()).isEqualTo("medilink.forum.post.created.v1");

        JsonNode node = json.readTree(json.writeValueAsString(e));
        assertThat(node.get("eventType").asText()).isEqualTo("FORUM_POST_CREATED");
        assertThat(node.get("postId").asLong()).isEqualTo(101L);
        assertThat(node.get("authorId").asLong()).isEqualTo(15L);
        assertThat(node.get("title").asText()).isEqualTo("Campagne de don de sang");
        assertThat(node.get("category").asText()).isEqualTo("Don de sang");
        assertThat(node.get("schemaVersion").asInt()).isEqualTo(1);
        assertThat(node.hasNonNull("eventId")).isTrue();
        assertThat(node.has("commentId")).as("les champs nuls ne sont pas envoyés").isFalse();
    }

    @Test
    void commentFromAnotherUserAlsoNotifiesThePostAuthor() {
        List<ForumIntegrationEvent> out = ForumIntegrationMapper.toIntegrationEvents(
                new CommentAddedEvent(7L, 101L, 15L, 22L, LocalDateTime.now()));

        assertThat(out).extracting(ForumIntegrationEvent::eventType)
                .containsExactly(ForumEventType.FORUM_COMMENT_ADDED, ForumEventType.FORUM_REPLY_RECEIVED);
        ForumIntegrationEvent reply = out.get(1);
        assertThat(reply.recipientId()).isEqualTo(15L);
        assertThat(reply.authorId()).isEqualTo(22L);
        assertThat(reply.routingKey()).isEqualTo("medilink.forum.reply.received.v1");
    }

    @Test
    void authorCommentingOwnPostDoesNotNotifyHimself() {
        List<ForumIntegrationEvent> out = ForumIntegrationMapper.toIntegrationEvents(
                new CommentAddedEvent(8L, 101L, 15L, 15L, LocalDateTime.now()));

        assertThat(out).extracting(ForumIntegrationEvent::eventType)
                .containsExactly(ForumEventType.FORUM_COMMENT_ADDED);
    }

    @Test
    void reportAndStatusChangeAreTranslated() {
        ForumIntegrationEvent report = ForumIntegrationMapper.toIntegrationEvents(
                new PostReportedEvent(3L, 101L, 30L, "Conseil dangereux", 2, LocalDateTime.now())).get(0);
        assertThat(report.eventType()).isEqualTo(ForumEventType.FORUM_POST_REPORTED);
        assertThat(report.reporterId()).isEqualTo(30L);
        assertThat(report.pendingReports()).isEqualTo(2L);

        ForumIntegrationEvent status = ForumIntegrationMapper.toIntegrationEvents(
                new PostStatusChangedEvent(101L, 15L, PostStatus.PUBLISHED, PostStatus.HIDDEN, "3 signalements",
                        LocalDateTime.now())).get(0);
        assertThat(status.routingKey()).isEqualTo("medilink.forum.post.status-changed.v1");
        assertThat(status.recipientId()).isEqualTo(15L);
        assertThat(status.newStatus()).isEqualTo("HIDDEN");
    }
}
