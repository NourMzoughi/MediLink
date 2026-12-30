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
    public Declarables consultations(Queue consultationCompletedQueue,
            @Value("${app.messaging.rdv-exchange:medical_events_exchange}") String name) {
        TopicExchange rdv = new TopicExchange(name);
        return new Declarables(rdv, BindingBuilder.bind(consultationCompletedQueue).to(rdv).with(CONSULTATION_COMPLETED_KEY));
    }

    @Bean
    public Declarables patientEvents(@Value("${app.messaging.patient-created-queue}") String name,
                                     TopicExchange medilinkExchange) {
        Queue queue = QueueBuilder.durable(name).singleActiveConsumer().build();
        return new Declarables(queue, BindingBuilder.bind(queue).to(medilinkExchange).with("medilink.user.profile.created.v1"));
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
