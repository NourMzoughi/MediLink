package com.medilink.userservice.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.boot.DefaultApplicationArguments;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class RabbitMQConfigTest {

    @Mock AmqpAdmin amqpAdmin;

    @Test
    void initializesTopologyAtStartup() throws Exception {
        RabbitMQConfig config = new RabbitMQConfig();
        UserEventsProperties props = new UserEventsProperties();
        props.setEnabled(true);

        config.rabbitTopologyInitializer(amqpAdmin, props).run(new DefaultApplicationArguments());

        verify(amqpAdmin).initialize();
    }

    @Test
    void doesNotFailStartupIfRabbitMqIsTemporarilyDown() {
        RabbitMQConfig config = new RabbitMQConfig();
        UserEventsProperties props = new UserEventsProperties();
        props.setEnabled(true);
        doThrow(new AmqpConnectException(new RuntimeException("Connection refused")))
                .when(amqpAdmin).initialize();

        assertThatCode(() -> config.rabbitTopologyInitializer(amqpAdmin, props)
                .run(new DefaultApplicationArguments())).doesNotThrowAnyException();
    }
}
