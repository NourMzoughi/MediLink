package com.medilink.forum.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Propriétés "forum.*" de application.yml. */
@ConfigurationProperties(prefix = "forum")
public class ForumProperties {

    private final Moderation moderation = new Moderation();
    private final Events events = new Events();

    public Moderation getModeration() { return moderation; }
    public Events getEvents() { return events; }

    public static class Moderation {
        /** Nombre de signalements en attente qui masque automatiquement un post. */
        private int autoHideThreshold = 3;

        public int getAutoHideThreshold() { return autoHideThreshold; }
        public void setAutoHideThreshold(int autoHideThreshold) { this.autoHideThreshold = autoHideThreshold; }
    }

    public static class Events {
        private boolean enabled = false;
        private String exchange = "forum.exchange";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public String getExchange() { return exchange; }
        public void setExchange(String exchange) { this.exchange = exchange; }
    }
}
