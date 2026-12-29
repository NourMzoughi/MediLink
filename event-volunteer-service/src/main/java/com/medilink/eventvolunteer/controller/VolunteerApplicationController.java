package com.medilink.eventvolunteer.controller;

import org.springframework.security.access.prepost.*;

import com.medilink.eventvolunteer.dto.VolunteerApplicationRequest;
import com.medilink.eventvolunteer.dto.VolunteerApplicationResponse;
import com.medilink.eventvolunteer.entity.VolunteerApplication;
import com.medilink.eventvolunteer.service.VolunteerApplicationService;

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

@Tag(name = "Candidatures", description = "Candidatures et attribution des places de bénévolat")
@RestController
@RequestMapping("/api/applications")
public class VolunteerApplicationController {

    private final VolunteerApplicationService service;

    public VolunteerApplicationController(
            VolunteerApplicationService service) {
        this.service = service;
    }

    // GET : Toutes les candidatures
    @Operation(summary = "Lister les candidatures")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Succès"),
            @ApiResponse(responseCode = "500", description = "Erreur interne",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','VOLUNTEER') and @identity.active()")
    @PostFilter("@identity.owns(filterObject.userId())")
    public List<VolunteerApplicationResponse> findAll() {
        return service.findAll()
                .stream()
                .map(this::toResponse)
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
    }

    // GET : Rechercher une candidature
    @Operation(summary = "Consulter une candidature")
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
    @PreAuthorize("hasAnyRole('ADMIN','VOLUNTEER') and @identity.active()")
    @PostAuthorize("@identity.owns(returnObject.userId())")
    public VolunteerApplicationResponse findById(
            @Parameter(description = "Identifiant de la ressource", example = "42") @PathVariable Long id) {

        return toResponse(service.findById(id));
    }

    // POST : Postuler à une mission
    @Operation(summary = "Déposer ou réactiver une candidature")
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
    @PreAuthorize("hasAnyRole('ADMIN','VOLUNTEER') and @identity.active() and @identity.owns(#request.userId())")
    public ResponseEntity<VolunteerApplicationResponse> apply(
            @Valid @RequestBody VolunteerApplicationRequest request) {

        VolunteerApplication application = service.apply(
                request.missionId(),
                request.userId()
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(toResponse(application));
    }

    // PATCH : Accepter une candidature
    @Operation(summary = "Accepter une candidature selon les places disponibles")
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
    @PatchMapping("/{id}/accept")
    @PreAuthorize("hasAnyRole('ADMIN') and @identity.active()")
    public VolunteerApplicationResponse accept(
            @Parameter(description = "Identifiant de la ressource", example = "42") @PathVariable Long id) {

        return toResponse(service.accept(id));
    }

    // PATCH : Refuser une candidature
    @Operation(summary = "Refuser une candidature en attente")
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
    @PatchMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('ADMIN') and @identity.active()")
    public VolunteerApplicationResponse reject(
            @Parameter(description = "Identifiant de la ressource", example = "42") @PathVariable Long id) {

        return toResponse(service.reject(id));
    }

    // PATCH : Annuler une candidature
    @Operation(summary = "Annuler une candidature")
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
    @PreAuthorize("hasAnyRole('ADMIN','VOLUNTEER') and @identity.active() and @identity.applicationOwner(#id)")
    public VolunteerApplicationResponse cancel(
            @Parameter(description = "Identifiant de la ressource", example = "42") @PathVariable Long id) {

        return toResponse(service.cancel(id));
    }

    // Conversion Entity vers Response DTO
    private VolunteerApplicationResponse toResponse(
            VolunteerApplication application) {

        return new VolunteerApplicationResponse(
                application.getId(),
                application.getMission().getId(),
                application.getUserId(),
                application.getAppliedAt(),
                application.getStatus(),
                application.getHoursCompleted()
        );
    }
}
