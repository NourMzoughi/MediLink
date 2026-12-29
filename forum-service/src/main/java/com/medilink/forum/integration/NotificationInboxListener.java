package com.medilink.forum.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medilink.forum.service.NotificationInboxService;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Consommateur asynchrone du centre de notifications : lit la file medilink.forum.notifications-inbox.v1
 * (événements du forum + événements de santé publiés) et les enregistre pour la page Notifications du front.
 */
@Component
@ConditionalOnExpression("${forum.events.enabled:false} and ${forum.notifications.enabled:true}")
public class NotificationInboxListener {

    private final ObjectMapper objectMapper;
    private final NotificationInboxService inbox;

    public NotificationInboxListener(ObjectMapper objectMapper, NotificationInboxService inbox) {
        this.objectMapper = objectMapper;
        this.inbox = inbox;
    }

    @RabbitListener(queues = "${forum.notifications.queue:medilink.forum.notifications-inbox.v1}")
    public void onMessage(Message message) {
        JsonNode json;
        try {
            json = objectMapper.readTree(message.getBody());
        } catch (IOException ex) {
            throw new AmqpRejectAndDontRequeueException("JSON illisible : " + ex.getMessage(), ex);
        }
        inbox.record(json, message.getMessageProperties().getReceivedRoutingKey());
    }
}
