package com.medilink.eventvolunteer.controller;

import org.springframework.security.access.prepost.*;

import com.medilink.eventvolunteer.dto.HealthEventRequest;
import com.medilink.eventvolunteer.dto.HealthEventResponse;
import com.medilink.eventvolunteer.entity.HealthEvent;
import com.medilink.eventvolunteer.enums.EventStatus;
import com.medilink.eventvolunteer.service.HealthEventService;

import com.medilink.eventvolunteer.exception.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Événements", description = "Cycle de vie des événements de santé")
@RestController
@RequestMapping("/api/events")
public class HealthEventController {

    private final HealthEventService service;

    public HealthEventController(HealthEventService service) {
        this.service = service;
    }

    // GET : Tous les événements
    @Operation(summary = "Lister les événements")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Succès"),
            @ApiResponse(responseCode = "500", description = "Erreur interne",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','PATIENT','DOCTOR','VOLUNTEER') and @identity.active()")
    @PostFilter("@identity.visible(filterObject.status())")
    public List<HealthEventResponse> findAll() {
        return service.findAll()
                .stream()
                .map(this::toResponse)
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
    }

    // GET : Rechercher par ID
    @Operation(summary = "Consulter un événement")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Succès"),
            @ApiResponse(responseCode = "400", description = "Requête ou règle métier invalide",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Ressource introuvable",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Erreur interne",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','PATIENT','DOCTOR','VOLUNTEER') and @identity.active()")
    @PostAuthorize("@identity.visible(returnObject.status())")
    public HealthEventResponse findById(@Parameter(description = "Identifiant de la ressource", example = "42") @PathVariable Long id) {
        return toResponse(service.findById(id));
    }

    // POST : Créer un événement
    @Operation(summary = "Créer un événement DRAFT")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Ressource créée ou réactivée"),
            @ApiResponse(responseCode = "400", description = "Requête ou règle métier invalide",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Ressource introuvable",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Conflit de statut, de capacité ou de données",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "502", description = "Réponse du service Utilisateur invalide",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "503", description = "Service Utilisateur indisponible",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "504", description = "Délai du service Utilisateur dépassé",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Erreur interne",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN') and @identity.active() and @identity.ownsOrganizer(#request.organizerId())")
    public ResponseEntity<HealthEventResponse> create(
            @Valid @RequestBody HealthEventRequest request) {

        HealthEvent event = service.create(toEntity(request));

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(toResponse(event));
    }

    // PUT : Modifier un événement
    @Operation(summary = "Modifier un événement")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Succès"),
            @ApiResponse(responseCode = "400", description = "Requête ou règle métier invalide",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Ressource introuvable",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Conflit de statut, de capacité ou de données",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Erreur interne",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN') and @identity.active() and @identity.ownsOrganizer(#request.organizerId())")
    public HealthEventResponse update(
            @Parameter(description = "Identifiant de la ressource", example = "42") @PathVariable Long id,
            @Valid @RequestBody HealthEventRequest request) {

        HealthEvent event = service.update(id, toEntity(request));

        return toResponse(event);
    }

    // PATCH : Modifier le statut
    @Operation(summary = "Publier, annuler ou terminer un événement")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Succès"),
            @ApiResponse(responseCode = "400", description = "Requête ou règle métier invalide",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Ressource introuvable",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Conflit de statut, de capacité ou de données",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Erreur interne",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN') and @identity.active()")
    public HealthEventResponse changeStatus(
            @Parameter(description = "Identifiant de la ressource", example = "42") @PathVariable Long id,
            @Parameter(description = "Statut cible", example = "PUBLISHED") @RequestParam EventStatus status) {

        return toResponse(service.changeStatus(id, status));
    }

    // DELETE : Supprimer un événement
    @Operation(summary = "Supprimer un événement sans inscription ni mission")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Ressource supprimée", content = @Content),
            @ApiResponse(responseCode = "400", description = "Requête ou règle métier invalide",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Ressource introuvable",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Conflit de statut, de capacité ou de données",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Erreur interne",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN') and @identity.active()")
    public ResponseEntity<Void> delete(@Parameter(description = "Identifiant de la ressource", example = "42") @PathVariable Long id) {

        service.delete(id);

        return ResponseEntity.noContent().build();
    }

    // Transformer Request DTO vers Entity
    private HealthEvent toEntity(HealthEventRequest request) {

        HealthEvent event = new HealthEvent();

        event.setTitle(request.title());
        event.setDescription(request.description());
        event.setType(request.type());
        event.setCity(request.city());
        event.setLocation(request.location());
        event.setStartDate(request.startDate());
        event.setEndDate(request.endDate());
        event.setCapacity(request.capacity());
        event.setOrganizerId(request.organizerId());

        return event;
    }

    // Transformer Entity vers Response DTO
    private HealthEventResponse toResponse(HealthEvent event) {

        return new HealthEventResponse(
                event.getId(),
                event.getTitle(),
                event.getDescription(),
                event.getType(),
                event.getCity(),
                event.getLocation(),
                event.getStartDate(),
                event.getEndDate(),
                event.getCapacity(),
                event.getStatus(),
                event.getOrganizerId()
        );
    }
}
