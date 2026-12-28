
package com.healthcare.billing.controller;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@org.springframework.context.annotation.Profile("rabbit-test")
@RestController
public class RabbitTestController {

    private final RabbitTemplate rabbitTemplate;

    public RabbitTestController(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @org.springframework.web.bind.annotation.PostMapping("/api/rabbit-test/send")
    public String sendMessage() {
        rabbitTemplate.convertAndSend(
                "billing.test.queue",
                "Test RabbitMQ depuis Billing Service"
        );

        return "Message envoyé à RabbitMQ avec succès !";
    }
}
