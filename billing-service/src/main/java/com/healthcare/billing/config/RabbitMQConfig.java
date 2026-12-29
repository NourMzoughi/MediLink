
package com.healthcare.billing.config;

import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@org.springframework.context.annotation.Profile("rabbit-test")
@Configuration
public class RabbitMQConfig {

    @Bean
    public Queue billingTestQueue() {
        return new Queue("billing.test.queue", true);
    }
}
