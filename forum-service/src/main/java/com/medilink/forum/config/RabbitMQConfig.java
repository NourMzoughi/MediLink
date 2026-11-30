package com.medilink.forum.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Étape 9 : topologie RabbitMQ du forum.
 * - exchange topic "forum.exchange"
 * - file "forum.events.audit" liée à "forum.#" (pratique pour voir les messages dans l'interface RabbitMQ)
 * Les autres microservices (notification, utilisateur...) créent leurs propres files liées à cet exchange,
 * par ex. "forum.comment.added".
 */
@Configuration
@ConditionalOnProperty(prefix = "forum.events", name = "enabled", havingValue = "true")
public class RabbitMQConfig {

    public static final String AUDIT_QUEUE = "forum.events.audit";

    @Bean
    public TopicExchange forumExchange(ForumProperties properties) {
        return new TopicExchange(properties.getEvents().getExchange(), true, false);
    }

    @Bean
    public Queue forumAuditQueue() {
        return QueueBuilder.durable(AUDIT_QUEUE).build();
    }

    @Bean
    public Binding forumAuditBinding(Queue forumAuditQueue, TopicExchange forumExchange) {
        return BindingBuilder.bind(forumAuditQueue).to(forumExchange).with("forum.#");
    }

    /** Messages en JSON (dates ISO grâce à l'ObjectMapper de Spring Boot). */
    @Bean
    public MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
