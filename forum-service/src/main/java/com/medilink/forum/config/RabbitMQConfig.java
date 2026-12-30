package com.medilink.forum.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medilink.forum.event.ForumEventType;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * Topologie RabbitMQ du forum (communication asynchrone).
 * <pre>
 *                         exchange topic "medilink.events" (commun à l'équipe)
 *  forum-service ──publie──▶ medilink.forum.post.created.v1 ──▶ Événement & Volontariat, Notification
 *                            medilink.forum.comment.added.v1 / reply.received.v1 / post.reported.v1 ──▶ Notification
 *  event-volunteer ─publie─▶ medilink.event-volunteer.health-event.published.v1 ──▶ forum (discussion auto)
 * </pre>
 * Le forum déclare :
 * <ul>
 *   <li>"medilink.notification.forum.v1" : file des notifications à envoyer (pour le futur service Notification) ;</li>
 *   <li>"medilink.forum.health-events.v1" + sa DLQ : événements de santé à republier en discussions.</li>
 * </ul>
 */
@Configuration
@ConditionalOnProperty(prefix = "forum.events", name = "enabled", havingValue = "true")
public class RabbitMQConfig {

    @Bean
    public TopicExchange medilinkEventsExchange(ForumProperties properties) {
        // Même déclaration que event-volunteer-service : durable, non auto-supprimé.
        return new TopicExchange(properties.getEvents().getExchange(), true, false);
    }

    /** File "Notification" : reçoit les événements du forum qui doivent déclencher une notification. */
    @Bean
    public Declarables notificationTopology(TopicExchange medilinkEventsExchange, ForumProperties properties) {
        Queue queue = QueueBuilder.durable(properties.getEvents().getNotificationQueue()).build();
        List<Declarable> declarables = new ArrayList<>();
        declarables.add(queue);
        for (ForumEventType type : List.of(ForumEventType.FORUM_POST_CREATED, ForumEventType.FORUM_COMMENT_ADDED,
                ForumEventType.FORUM_REPLY_RECEIVED, ForumEventType.FORUM_POST_REPORTED,
                ForumEventType.FORUM_POST_STATUS_CHANGED)) {
            declarables.add(BindingBuilder.bind(queue).to(medilinkEventsExchange).with(type.routingKey()));
        }
        return new Declarables(declarables);
    }

    /** File entrante : événements de santé publiés -> discussions automatiques. Après 3 échecs -> DLQ. */
    @Bean
    @ConditionalOnProperty(prefix = "forum.integration.health-events", name = "enabled", havingValue = "true", matchIfMissing = true)
    public Declarables healthEventsTopology(TopicExchange medilinkEventsExchange, ForumProperties properties) {
        ForumProperties.HealthEvents cfg = properties.getIntegration().getHealthEvents();
        String dlq = cfg.getQueue() + ".dlq";
        Queue queue = QueueBuilder.durable(cfg.getQueue())
                .deadLetterExchange("")
                .deadLetterRoutingKey(dlq)
                .build();
        Binding binding = BindingBuilder.bind(queue).to(medilinkEventsExchange).with(cfg.getRoutingKey());
        return new Declarables(queue, QueueBuilder.durable(dlq).build(), binding);
    }

    /**
     * Centre de notifications : file lue par le forum lui-même pour la page Notifications du front.
     * Reçoit tous les événements du forum (medilink.forum.#) et les événements de santé publiés.
     */
    @Bean
    @ConditionalOnProperty(prefix = "forum.notifications", name = "enabled", havingValue = "true", matchIfMissing = true)
    public Declarables notificationInboxTopology(TopicExchange medilinkEventsExchange, ForumProperties properties,
            @org.springframework.beans.factory.annotation.Value("${forum.notifications.queue:medilink.forum.notifications-inbox.v1}") String queueName) {
        Queue queue = QueueBuilder.durable(queueName).build();
        return new Declarables(queue,
                BindingBuilder.bind(queue).to(medilinkEventsExchange).with("medilink.forum.#"),
                BindingBuilder.bind(queue).to(medilinkEventsExchange)
                        .with(properties.getIntegration().getHealthEvents().getRoutingKey()));
    }

    /** Messages sortants en JSON (dates ISO grâce à l'ObjectMapper de Spring Boot). */
    @Bean
    public MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
