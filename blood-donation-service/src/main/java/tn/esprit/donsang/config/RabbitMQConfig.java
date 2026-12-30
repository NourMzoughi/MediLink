package tn.esprit.donsang.config;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {
    public static final String QUEUE = "medilink.blood-donation.events.v1";
    public static final String KEY = "medilink.event-volunteer.health-event.published.v1";

    @Bean
    Declarables bloodDonationTopology() {
        var events = new TopicExchange("medilink.events");
        var deadLetters = new DirectExchange("medilink.blood-donation.dlx");
        var dlq = QueueBuilder.durable(QUEUE + ".dlq").build();
        var queue = QueueBuilder.durable(QUEUE).deadLetterExchange(deadLetters.getName())
                .deadLetterRoutingKey(dlq.getName()).build();
        return new Declarables(events, deadLetters, queue, dlq,
                BindingBuilder.bind(queue).to(events).with(KEY),
                BindingBuilder.bind(dlq).to(deadLetters).with(dlq.getName()));
    }
}
