package com.medilink.userservice.config;

import com.medilink.userservice.event.UserEventType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * Topologie RabbitMQ de user-service : déclare l'exchange commun "medilink.events"
 * et la file dédiée "medilink.notification.user.v1" (+ DLQ) pour les événements utilisateur.
 */
@Configuration
@EnableConfigurationProperties(UserEventsProperties.class)
public class RabbitMQConfig {

    private static final Logger log = LoggerFactory.getLogger(RabbitMQConfig.class);

    @Bean
    @ConditionalOnProperty(prefix = "user.events", name = "enabled", havingValue = "true")
    public TopicExchange medilinkEventsExchange(UserEventsProperties properties) {
        return new TopicExchange(properties.getExchange(), true, false);
    }

    @Bean
    @ConditionalOnProperty(prefix = "user.events", name = "enabled", havingValue = "true")
    public Declarables userNotificationTopology(TopicExchange medilinkEventsExchange,
                                                UserEventsProperties properties) {
        String queueName = properties.getNotificationQueue();
        String dlqName = queueName + ".dlq";
        Queue queue = QueueBuilder.durable(queueName)
                .deadLetterExchange("")
                .deadLetterRoutingKey(dlqName)
                .build();

        List<Declarable> declarables = new ArrayList<>();
        declarables.add(queue);
        declarables.add(QueueBuilder.durable(dlqName).build());
        for (UserEventType type : UserEventType.values()) {
            declarables.add(BindingBuilder.bind(queue).to(medilinkEventsExchange).with(type.routingKey()));
        }
        return new Declarables(declarables);
    }

    /**
     * Force RabbitAdmin à déclarer l'exchange et les files dès le démarrage (sans attendre un premier envoi).
     */
    @Bean
    @ConditionalOnProperty(prefix = "user.events", name = "enabled", havingValue = "true")
    public ApplicationRunner rabbitTopologyInitializer(AmqpAdmin amqpAdmin, UserEventsProperties properties) {
        return args -> {
            try {
                amqpAdmin.initialize();
                log.info("Topologie RabbitMQ initialisée : exchange={}, queue={}",
                        properties.getExchange(), properties.getNotificationQueue());
            } catch (RuntimeException ex) {
                log.warn("RabbitMQ indisponible au démarrage pour déclarer la topologie : {}", ex.getMessage());
            }
        };
    }
}
