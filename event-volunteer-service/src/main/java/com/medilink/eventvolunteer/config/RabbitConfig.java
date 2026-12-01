package com.medilink.eventvolunteer.config;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class RabbitConfig {

    public static final String EVENTS = "medilink.events";
    public static final String DEMO_QUEUE = "medilink.event-volunteer.demo.v1";
    public static final String DEMO_DLQ = DEMO_QUEUE + ".dlq";

    @Bean
    TopicExchange eventExchange() {
        return new TopicExchange(EVENTS);
    }

    @Bean
    @Profile("messaging-demo")
    Declarables demoTopology(TopicExchange eventExchange) {
        var queue = QueueBuilder.durable(DEMO_QUEUE)
                .deadLetterExchange("")
                .deadLetterRoutingKey(DEMO_DLQ)
                .build();
        return new Declarables(queue, QueueBuilder.durable(DEMO_DLQ).build(),
                BindingBuilder.bind(queue).to(eventExchange).with("medilink.event-volunteer.*.*.v1"));
    }
}
