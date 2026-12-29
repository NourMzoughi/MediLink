package com.medilink.forum.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Propriétés "forum.*" de application.yml. */
@ConfigurationProperties(prefix = "forum")
public class ForumProperties {

    private final Moderation moderation = new Moderation();
    private final Events events = new Events();
    private final Integration integration = new Integration();

    public Moderation getModeration() { return moderation; }
    public Events getEvents() { return events; }
    public Integration getIntegration() { return integration; }

    public static class Moderation {
        /** Nombre de signalements en attente qui masque automatiquement un post. */
        private int autoHideThreshold = 3;

        public int getAutoHideThreshold() { return autoHideThreshold; }
        public void setAutoHideThreshold(int autoHideThreshold) { this.autoHideThreshold = autoHideThreshold; }
    }

    public static class Events {
        private boolean enabled = false;
        /** Exchange topic commun à toute l'équipe MediLink. */
        private String exchange = "medilink.events";
        /** File que le futur service Notification consommera (déclarée par le forum en attendant). */
        private String notificationQueue = "medilink.notification.forum.v1";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public String getExchange() { return exchange; }
        public void setExchange(String exchange) { this.exchange = exchange; }

        public String getNotificationQueue() { return notificationQueue; }
        public void setNotificationQueue(String notificationQueue) { this.notificationQueue = notificationQueue; }
    }

    /** Événements reçus des autres microservices. */
    public static class Integration {
        private final HealthEvents healthEvents = new HealthEvents();

        public HealthEvents getHealthEvents() { return healthEvents; }
    }

    /** Republication des événements de santé (service Événement & Volontariat) en discussions du forum. */
    public static class HealthEvents {
        /** true = écouter medilink.event-volunteer.health-event.published.v1 (nécessite forum.events.enabled=true). */
        private boolean enabled = true;
        private String queue = "medilink.forum.health-events.v1";
        private String routingKey = "medilink.event-volunteer.health-event.published.v1";
        /** Catégorie utilisée pour un événement de type BLOOD_DONATION. */
        private String bloodDonationCategory = "Don de sang";
        /** Catégorie utilisée pour les autres types d'événements. */
        private String defaultCategory = "Santé générale";
        /** Auteur du post si l'organisateur est inconnu (compte système). */
        private Long systemAuthorId = 1L;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public String getQueue() { return queue; }
        public void setQueue(String queue) { this.queue = queue; }

        public String getRoutingKey() { return routingKey; }
        public void setRoutingKey(String routingKey) { this.routingKey = routingKey; }

        public String getBloodDonationCategory() { return bloodDonationCategory; }
        public void setBloodDonationCategory(String bloodDonationCategory) { this.bloodDonationCategory = bloodDonationCategory; }

        public String getDefaultCategory() { return defaultCategory; }
        public void setDefaultCategory(String defaultCategory) { this.defaultCategory = defaultCategory; }

        public Long getSystemAuthorId() { return systemAuthorId; }
        public void setSystemAuthorId(Long systemAuthorId) { this.systemAuthorId = systemAuthorId; }
    }
}
