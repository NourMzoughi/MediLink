package com.medilink.forum.service;

import com.medilink.forum.client.EventVolunteerClient;
import com.medilink.forum.config.ForumProperties;
import com.medilink.forum.entity.ForumCategory;
import com.medilink.forum.entity.ForumPost;
import com.medilink.forum.entity.ProcessedMessage;
import com.medilink.forum.integration.HealthEventSummary;
import com.medilink.forum.integration.VolunteerDomainEvent;
import com.medilink.forum.repository.ForumCategoryRepository;
import com.medilink.forum.repository.ProcessedMessageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HealthEventDiscussionServiceTest {

    @Mock ProcessedMessageRepository processedMessages;
    @Mock ForumCategoryRepository categoryRepository;
    @Mock ForumPostService postService;
    @Mock EventVolunteerClient eventVolunteerClient;

    HealthEventDiscussionService service;
    ForumCategory bloodDonation;
    ForumCategory general;

    @BeforeEach
    void setUp() {
        lenient().when(processedMessages.claim(any(), anyString())).thenReturn(1);
        service = new HealthEventDiscussionService(processedMessages, categoryRepository, postService,
                eventVolunteerClient, new ForumProperties());
        bloodDonation = new ForumCategory("Don de sang", "");
        bloodDonation.setId(5L);
        general = new ForumCategory("Santé générale", "");
        general.setId(1L);
        lenient().when(categoryRepository.findByNameIgnoreCase("Don de sang")).thenReturn(Optional.of(bloodDonation));
        lenient().when(categoryRepository.findByNameIgnoreCase("Santé générale")).thenReturn(Optional.of(general));
        lenient().when(postService.createSystemPost(any(), anyLong(), anyString(), anyString())).thenAnswer(inv -> {
            ForumPost post = new ForumPost();
            post.setId(77L);
            return post;
        });
    }

    private VolunteerDomainEvent published(UUID id, long healthEventId) {
        return new VolunteerDomainEvent(id, "HealthEventPublished", "2026-12-01T10:00:00Z", 1, healthEventId, null, null);
    }

    @Test
    void bloodDonationEventBecomesDiscussionInDonDeSangByOrganizer() {
        UUID id = UUID.randomUUID();
        when(eventVolunteerClient.getEvent(42L)).thenReturn(new HealthEventSummary(42L, "Campagne de don de sang",
                "Collecte au CHU", "BLOOD_DONATION", "Tunis", "CHU Charles Nicolle",
                LocalDateTime.of(2026, 12, 20, 9, 0), LocalDateTime.of(2026, 12, 20, 17, 0), 80, "PUBLISHED", 15L));

        Optional<Long> postId = service.republish(published(id, 42L));

        assertThat(postId).contains(77L);
        ArgumentCaptor<String> title = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> content = ArgumentCaptor.forClass(String.class);
        verify(postService).createSystemPost(eq(bloodDonation), eq(15L), title.capture(), content.capture());
        assertThat(title.getValue()).isEqualTo("Événement : Campagne de don de sang");
        assertThat(content.getValue()).contains("Collecte au CHU", "CHU Charles Nicolle, Tunis", "20/12/2026", "80");
        verify(processedMessages).save(any(ProcessedMessage.class));
    }

    @Test
    void snapshotInMessageIsUsedWithoutCallingEventService() {
        HealthEventSummary snapshot = new HealthEventSummary(null, "Collecte fictive", "Collecte universitaire",
                "BLOOD_DONATION", "Tunis", "Centre fictif", LocalDateTime.of(2026, 12, 15, 10, 0),
                LocalDateTime.of(2026, 12, 15, 12, 0), 12, null, 1L);
        VolunteerDomainEvent message = new VolunteerDomainEvent(UUID.randomUUID(), "HealthEventPublished",
                "2026-12-08T10:00:00Z", 1, 17L, null, snapshot);

        assertThat(service.republish(message)).contains(77L);

        verifyNoInteractions(eventVolunteerClient);
        verify(postService).createSystemPost(eq(bloodDonation), eq(1L), eq("Événement : Collecte fictive"), anyString());
    }

    @Test
    void duplicateMessageIsIgnored() {
        UUID id = UUID.randomUUID();
        when(processedMessages.claim(id, "HealthEventPublished")).thenReturn(0);

        assertThat(service.republish(published(id, 42L))).isEmpty();

        verifyNoInteractions(eventVolunteerClient);
        verify(postService, never()).createSystemPost(any(), anyLong(), anyString(), anyString());
    }

    @Test
    void whenEventServiceIsDownAGenericDiscussionIsCreated() {
        when(eventVolunteerClient.getEvent(9L)).thenThrow(new RuntimeException("Connection refused"));

        assertThat(service.republish(published(UUID.randomUUID(), 9L))).contains(77L);

        verify(postService).createSystemPost(eq(general), eq(1L), eq("Nouvel événement de santé n°9"), anyString());
    }
}
