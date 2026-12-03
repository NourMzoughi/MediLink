package tn.esprit.medilink.medicalrecord.messaging;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String CONSULTATION_COMPLETED_KEY = "consultation.completed";

    @Bean
    public TopicExchange medilinkExchange(@Value("${app.messaging.exchange}") String exchange) {
        return ExchangeBuilder.topicExchange(exchange).durable(true).build();
    }

    @Bean
    public Queue consultationCompletedQueue(@Value("${app.messaging.consultation-completed-queue}") String name) {
        return QueueBuilder.durable(name).build();
    }

    @Bean
    public Binding consultationCompletedBinding(Queue consultationCompletedQueue, TopicExchange medilinkExchange) {
        return BindingBuilder.bind(consultationCompletedQueue).to(medilinkExchange).with(CONSULTATION_COMPLETED_KEY);
    }

    @Bean
    public MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter jsonMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter);
        return template;
    }
}
