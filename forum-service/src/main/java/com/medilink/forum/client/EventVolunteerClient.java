package com.medilink.forum.client;

import com.medilink.forum.integration.HealthEventSummary;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Appel synchrone vers event-volunteer-service pour lire le détail d'un événement de santé
 * quand le forum reçoit "HealthEventPublished" (le message ne contient que l'identifiant).
 * - url vide  -> résolution par Eureka (nom "event-volunteer-service")
 * - url fixée -> appel direct (ex. http://localhost:8085)
 */
@FeignClient(name = "event-volunteer-service", url = "${forum.clients.event-volunteer-service.url:}")
public interface EventVolunteerClient {

    @GetMapping("/api/events/{id}")
    HealthEventSummary getEvent(@PathVariable("id") Long id);
}
