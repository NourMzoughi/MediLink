package com.medilink.forum.event;

/**
 * Événement métier du forum (étape 9).
 * Publié en interne avec ApplicationEventPublisher, puis envoyé à RabbitMQ
 * APRÈS le commit de la transaction (voir RabbitForumEventPublisher).
 */
public interface ForumEvent {

    /** Clé de routage RabbitMQ, ex. "forum.post.created". */
    String routingKey();
}
