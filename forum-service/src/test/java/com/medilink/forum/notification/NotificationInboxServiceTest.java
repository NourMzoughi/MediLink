package com.medilink.forum.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medilink.forum.dto.NotificationResponse;
import com.medilink.forum.entity.ForumNotification;
import com.medilink.forum.service.NotificationInboxService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Centre de notifications : traduction des messages RabbitMQ, déduplication et visibilité par utilisateur. */
@SpringBootTest
@ActiveProfiles("test")
class NotificationInboxServiceTest {

    @Autowired NotificationInboxService inbox;
    @Autowired ObjectMapper json;

    private com.fasterxml.jackson.databind.JsonNode msg(String body) throws Exception {
        return json.readTree(body);
    }

    @Test
    void replyReceivedIsOnlyForThePostAuthorAndStoredOnce() throws Exception {
        String id = UUID.randomUUID().toString();
        var reply = msg("{\"eventId\":\"" + id + "\",\"eventType\":\"FORUM_REPLY_RECEIVED\",\"postId\":7,\"authorId\":11,\"recipientId\":7001}");

        assertThat(inbox.record(reply, "medilink.forum.reply.received.v1")).isTrue();
        assertThat(inbox.record(reply, "medilink.forum.reply.received.v1")).isFalse(); // message livré deux fois

        List<NotificationResponse> forAuthor = inbox.visibleTo(7001L, false, 50);
        assertThat(forAuthor).filteredOn(n -> n.type().equals("FORUM_REPLY_RECEIVED") && Long.valueOf(7001L).equals(n.recipientId())).hasSize(1);
        assertThat(inbox.visibleTo(7002L, false, 50)).noneMatch(n -> Long.valueOf(7001L).equals(n.recipientId()));
    }

    @Test
    void reportsAreOnlyVisibleToStaff() throws Exception {
        var report = msg("{\"eventId\":\"" + UUID.randomUUID() + "\",\"eventType\":\"FORUM_POST_REPORTED\",\"postId\":9,"
                + "\"reporterId\":12,\"reason\":\"spam\",\"pendingReports\":1}");
        assertThat(inbox.record(report, "medilink.forum.post.reported.v1")).isTrue();

        assertThat(inbox.visibleTo(8001L, true, 100)).anyMatch(n -> n.type().equals("FORUM_POST_REPORTED") && n.message().contains("spam"));
        assertThat(inbox.visibleTo(8001L, false, 100)).noneMatch(n -> n.type().equals("FORUM_POST_REPORTED"));
    }

    @Test
    void healthEventPublishedIsBroadcast() throws Exception {
        var event = msg("{\"eventId\":\"" + UUID.randomUUID() + "\",\"eventType\":\"HealthEventPublished\",\"schemaVersion\":1,"
                + "\"healthEventId\":42,\"healthEvent\":{\"title\":\"Collecte Tunis\",\"type\":\"BLOOD_DONATION\","
                + "\"city\":\"Tunis\",\"startDate\":\"2026-12-31T10:00:00\"}}");
        assertThat(inbox.record(event, "medilink.event-volunteer.health-event.published.v1")).isTrue();
        assertThat(inbox.visibleTo(9001L, false, 100))
                .anyMatch(n -> n.title().equals("Nouvel événement de santé : Collecte Tunis") && n.audience().equals("ALL"));
    }

    @Test
    void commentAddedAndInvalidMessagesAreIgnored() throws Exception {
        assertThat(NotificationInboxService.toNotification(
                msg("{\"eventId\":\"" + UUID.randomUUID() + "\",\"eventType\":\"FORUM_COMMENT_ADDED\",\"postId\":1}"), "k")).isEmpty();
        assertThat(NotificationInboxService.toNotification(msg("{\"eventType\":\"FORUM_POST_CREATED\"}"), "k")).isEmpty();
        assertThat(NotificationInboxService.toNotification(
                msg("{\"eventId\":\"pas-un-uuid\",\"eventType\":\"FORUM_POST_CREATED\"}"), "k")).isEmpty();
        ForumNotification created = NotificationInboxService.toNotification(
                msg("{\"eventId\":\"" + UUID.randomUUID() + "\",\"eventType\":\"FORUM_POST_CREATED\",\"postId\":3,"
                        + "\"authorId\":10,\"title\":\"Bonjour\",\"category\":\"Nutrition\"}"), "k").orElseThrow();
        assertThat(created.getAudience()).isEqualTo(ForumNotification.Audience.ALL);
        assertThat(created.getTitle()).isEqualTo("Nouvelle discussion : Bonjour");
    }
}
