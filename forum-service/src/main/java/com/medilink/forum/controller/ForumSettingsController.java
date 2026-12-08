package com.medilink.forum.controller;

import com.medilink.forum.config.ForumProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/** Montre d'où vient la configuration du forum (fichier local ou Config Server) et ses valeurs utiles. */
@RestController
@RequestMapping("/api/forum/settings")
@Tag(name = "Configuration", description = "Valeurs effectives (Config Server ou application.yml)")
public class ForumSettingsController {

    private final ForumProperties properties;
    private final String configSource;

    public ForumSettingsController(ForumProperties properties,
                                   @Value("${forum.config-source:local}") String configSource) {
        this.properties = properties;
        this.configSource = configSource;
    }

    @GetMapping
    @Operation(summary = "Source de la configuration et valeurs effectives du forum")
    public Map<String, Object> settings() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("configSource", configSource);
        out.put("autoHideThreshold", properties.getModeration().getAutoHideThreshold());
        out.put("eventsEnabled", properties.getEvents().isEnabled());
        out.put("eventsExchange", properties.getEvents().getExchange());
        out.put("notificationQueue", properties.getEvents().getNotificationQueue());
        out.put("healthEventsQueue", properties.getIntegration().getHealthEvents().getQueue());
        out.put("bloodDonationCategory", properties.getIntegration().getHealthEvents().getBloodDonationCategory());
        return out;
    }
}
