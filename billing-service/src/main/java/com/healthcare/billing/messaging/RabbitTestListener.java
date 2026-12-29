
package com.healthcare.billing.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@org.springframework.context.annotation.Profile("rabbit-test")
@Component
public class RabbitTestListener {

    @RabbitListener(queues = "billing.test.queue")
    public void receive(String message) {
        System.out.println("Billing test message received");
    }
}
