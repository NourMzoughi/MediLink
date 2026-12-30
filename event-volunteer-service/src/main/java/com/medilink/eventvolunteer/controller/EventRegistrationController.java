package com.medilink.eventvolunteer.controller;

import org.springframework.security.access.prepost.*;

import com.medilink.eventvolunteer.dto.EventRegistrationRequest;
import com.medilink.eventvolunteer.dto.EventRegistrationResponse;
import com.medilink.eventvolunteer.entity.EventRegistration;
import com.medilink.eventvolunteer.service.EventRegistrationService;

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

@Tag(name = "Inscriptions", description = "Inscriptions des participants et gestion des places")
@RestController
@RequestMapping("/api/registrations")
public class EventRegistrationController {

    private final EventRegistrationService service;

    public EventRegistrationController(
            EventRegistrationService service) {
        this.service = service;
    }

    // GET : Toutes les inscriptions
    @Operation(summary = "Lister les inscriptions")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Succès"),
            @ApiResponse(responseCode = "500", description = "Erreur interne",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','PATIENT','VOLUNTEER') and @identity.active()")
    @PostFilter("@identity.owns(filterObject.userId())")
    public List<EventRegistrationResponse> findAll() {
        return service.findAll()
                .stream()
                .map(this::toResponse)
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
    }

    // GET : Rechercher une inscription
    @Operation(summary = "Consulter une inscription")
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
    @PreAuthorize("hasAnyRole('ADMIN','PATIENT','VOLUNTEER') and @identity.active()")
    @PostAuthorize("@identity.owns(returnObject.userId())")
    public EventRegistrationResponse findById(
            @Parameter(description = "Identifiant de la ressource", example = "42") @PathVariable Long id) {

        return toResponse(service.findById(id));
    }

    // POST : Inscrire un participant
    @Operation(summary = "Inscrire ou réactiver un participant")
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
    @PreAuthorize("hasAnyRole('ADMIN','PATIENT','VOLUNTEER') and @identity.active() and @identity.owns(#request.userId())")
    public ResponseEntity<EventRegistrationResponse> register(
            @Valid @RequestBody EventRegistrationRequest request) {

        EventRegistration registration = service.register(
                request.eventId(),
                request.userId()
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(toResponse(registration));
    }

    // PATCH : Confirmer une inscription
    @Operation(summary = "Confirmer une inscription selon la capacité")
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
    @PatchMapping("/{id}/confirm")
    @PreAuthorize("hasAnyRole('ADMIN') and @identity.active()")
    public EventRegistrationResponse confirm(
            @Parameter(description = "Identifiant de la ressource", example = "42") @PathVariable Long id) {

        return toResponse(service.confirm(id));
    }

    // PATCH : Annuler une inscription
    @Operation(summary = "Annuler une inscription")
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
    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','PATIENT','VOLUNTEER') and @identity.active() and @identity.registrationOwner(#id)")
    public EventRegistrationResponse cancel(
            @Parameter(description = "Identifiant de la ressource", example = "42") @PathVariable Long id) {

        return toResponse(service.cancel(id));
    }

    // Conversion Entity vers DTO Response
    private EventRegistrationResponse toResponse(
            EventRegistration registration) {

        return new EventRegistrationResponse(
                registration.getId(),
                registration.getEvent().getId(),
                registration.getUserId(),
                registration.getRegisteredAt(),
                registration.getStatus()
        );
    }
}
