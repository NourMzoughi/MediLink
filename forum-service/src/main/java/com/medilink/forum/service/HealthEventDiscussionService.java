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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * Republie un événement de santé du service Événement & Volontariat sous forme de discussion du forum.
 * <ol>
 *   <li>déduplication par eventId (un message déjà traité est ignoré) ;</li>
 *   <li>détail de l'événement : photographie « healthEvent » du message, sinon OpenFeign (GET /api/events/{id}) ;</li>
 *   <li>création d'un post « Événement : … » dans la catégorie « Don de sang » ou « Santé générale ».</li>
 * </ol>
 * Si event-volunteer-service ne répond pas, une discussion générique est quand même créée.
 * La création du post déclenche à son tour FORUM_POST_CREATED (notification).
 */
@Service
public class HealthEventDiscussionService {

    private static final Logger log = LoggerFactory.getLogger(HealthEventDiscussionService.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm");
    private static final int MAX_TITLE = 200;

    private final ProcessedMessageRepository processedMessages;
    private final ForumCategoryRepository categoryRepository;
    private final ForumPostService postService;
    private final EventVolunteerClient eventVolunteerClient;
    private final ForumProperties properties;

    public HealthEventDiscussionService(ProcessedMessageRepository processedMessages,
                                        ForumCategoryRepository categoryRepository,
                                        ForumPostService postService,
                                        EventVolunteerClient eventVolunteerClient,
                                        ForumProperties properties) {
        this.processedMessages = processedMessages;
        this.categoryRepository = categoryRepository;
        this.postService = postService;
        this.eventVolunteerClient = eventVolunteerClient;
        this.properties = properties;
    }

    /** @return l'identifiant du post créé, ou vide si le message avait déjà été traité. */
    @Transactional
    public Optional<Long> republish(VolunteerDomainEvent message) {
        if (processedMessages.existsById(message.eventId())) {
            log.info("Événement de santé {} déjà republié : doublon ignoré", message.eventId());
            return Optional.empty();
        }

        // 1) photographie incluse dans le message (contrat v1 actuel) ; 2) sinon appel OpenFeign
        HealthEventSummary event = message.healthEvent() != null
                ? message.healthEvent()
                : fetchDetails(message.healthEventId());
        ForumProperties.HealthEvents cfg = properties.getIntegration().getHealthEvents();

        ForumCategory category = findCategory(event != null && HealthEventSummary.BLOOD_DONATION.equals(event.type())
                ? cfg.getBloodDonationCategory() : cfg.getDefaultCategory());
        Long authorId = event != null && event.organizerId() != null ? event.organizerId() : cfg.getSystemAuthorId();

        ForumPost post = postService.createSystemPost(category, authorId,
                buildTitle(message.healthEventId(), event), buildContent(message.healthEventId(), event));
        processedMessages.save(new ProcessedMessage(message.eventId(), message.eventType(), post.getId()));

        log.info("Événement de santé {} republié en discussion n°{} (catégorie « {} »)",
                message.healthEventId(), post.getId(), category.getName());
        return Optional.of(post.getId());
    }

    private HealthEventSummary fetchDetails(Long healthEventId) {
        try {
            return eventVolunteerClient.getEvent(healthEventId);
        } catch (RuntimeException ex) {
            log.warn("event-volunteer-service injoignable pour l'événement {} ({}) : discussion générique créée",
                    healthEventId, ex.getClass().getSimpleName());
            return null;
        }
    }

    private ForumCategory findCategory(String name) {
        return categoryRepository.findByNameIgnoreCase(name)
                .or(() -> categoryRepository.findByNameIgnoreCase(properties.getIntegration().getHealthEvents().getDefaultCategory()))
                .or(() -> categoryRepository.findAll().stream().findFirst())
                .orElseGet(() -> categoryRepository.save(new ForumCategory(name, "Événements de santé et volontariat")));
    }

    static String buildTitle(Long healthEventId, HealthEventSummary event) {
        String title = event != null && event.title() != null && !event.title().isBlank()
                ? "Événement : " + event.title().trim()
                : "Nouvel événement de santé n°" + healthEventId;
        return title.length() > MAX_TITLE ? title.substring(0, MAX_TITLE) : title;
    }

    static String buildContent(Long healthEventId, HealthEventSummary event) {
        if (event == null) {
            return "Un nouvel événement de santé (n°" + healthEventId + ") vient d'être publié dans le module "
                    + "Événements & Volontariat. Consultez-le pour vous inscrire ou devenir volontaire, "
                    + "et échangez ici avec la communauté.";
        }
        StringBuilder sb = new StringBuilder();
        if (event.description() != null && !event.description().isBlank()) {
            sb.append(event.description().trim()).append("\n\n");
        }
        if (event.startDate() != null) {
            sb.append("Date : ").append(DATE.format(event.startDate()));
            if (event.endDate() != null) {
                sb.append(" → ").append(DATE.format(event.endDate()));
            }
            sb.append('\n');
        }
        String place = joinNonBlank(event.location(), event.city());
        if (!place.isEmpty()) {
            sb.append("Lieu : ").append(place).append('\n');
        }
        if (event.capacity() != null) {
            sb.append("Places : ").append(event.capacity()).append('\n');
        }
        sb.append("\nInscriptions et missions de volontariat : module Événements & Volontariat (événement n°")
                .append(healthEventId).append("). Posez vos questions ici !");
        return sb.toString();
    }

    private static String joinNonBlank(String a, String b) {
        boolean hasA = a != null && !a.isBlank();
        boolean hasB = b != null && !b.isBlank();
        if (hasA && hasB) return a.trim() + ", " + b.trim();
        if (hasA) return a.trim();
        if (hasB) return b.trim();
        return "";
    }
}
