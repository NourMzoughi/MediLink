package com.medilink.userservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriétés de messagerie asynchrone RabbitMQ pour user-service (préfixe "user.events").
 */
@ConfigurationProperties(prefix = "user.events")
public class UserEventsProperties {

    private boolean enabled = false;
    private String exchange = "medilink.events";
    private String notificationQueue = "medilink.notification.user.v1";

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getExchange() {
        return exchange;
    }

    public void setExchange(String exchange) {
        this.exchange = exchange;
    }

    public String getNotificationQueue() {
        return notificationQueue;
    }

    public void setNotificationQueue(String notificationQueue) {
        this.notificationQueue = notificationQueue;
    }
}
