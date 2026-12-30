package com.medilink.eventvolunteer.controller;

import org.springframework.security.access.prepost.*;

import com.medilink.eventvolunteer.dto.VolunteerMissionRequest;
import com.medilink.eventvolunteer.dto.VolunteerMissionResponse;
import com.medilink.eventvolunteer.entity.VolunteerMission;
import com.medilink.eventvolunteer.service.VolunteerMissionService;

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

@Tag(name = "Missions", description = "Missions de bénévolat associées aux événements")
@RestController
@RequestMapping("/api/missions")
public class VolunteerMissionController {

    private final VolunteerMissionService service;

    public VolunteerMissionController(
            VolunteerMissionService service) {
        this.service = service;
    }

    // GET : Toutes les missions
    @Operation(summary = "Lister les missions")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Succès"),
            @ApiResponse(responseCode = "500", description = "Erreur interne",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','VOLUNTEER') and @identity.active()")
    @PostFilter("@identity.missionVisible(filterObject.eventId())")
    public List<VolunteerMissionResponse> findAll() {
        return service.findAll()
                .stream()
                .map(this::toResponse)
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
    }

    // GET : Rechercher une mission
    @Operation(summary = "Consulter une mission")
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
    @PostAuthorize("@identity.missionVisible(returnObject.eventId())")
    public VolunteerMissionResponse findById(
            @Parameter(description = "Identifiant de la ressource", example = "42") @PathVariable Long id) {

        return toResponse(service.findById(id));
    }

    // POST : Créer une mission
    @Operation(summary = "Créer une mission au sein d’un événement")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Ressource créée ou réactivée"),
            @ApiResponse(responseCode = "400", description = "Requête ou règle métier invalide",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Ressource introuvable",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Conflit de statut, de capacité ou de données",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Erreur interne",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN') and @identity.active()")
    public ResponseEntity<VolunteerMissionResponse> create(
            @Valid @RequestBody VolunteerMissionRequest request) {

        VolunteerMission mission = service.create(
                request.eventId(),
                toEntity(request)
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(toResponse(mission));
    }

    // PUT : Modifier une mission
    @Operation(summary = "Modifier une mission")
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
    @PreAuthorize("hasAnyRole('ADMIN') and @identity.active()")
    public VolunteerMissionResponse update(
            @Parameter(description = "Identifiant de la ressource", example = "42") @PathVariable Long id,
            @Valid @RequestBody VolunteerMissionRequest request) {

        return toResponse(service.update(id, request.eventId(), toEntity(request)));
    }

    // DELETE : Supprimer une mission
    @Operation(summary = "Supprimer une mission sans candidature")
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
    public ResponseEntity<Void> delete(
            @Parameter(description = "Identifiant de la ressource", example = "42") @PathVariable Long id) {

        service.delete(id);

        return ResponseEntity.noContent().build();
    }

    // Conversion Request DTO vers Entity
    private VolunteerMission toEntity(
            VolunteerMissionRequest request) {

        VolunteerMission mission = new VolunteerMission();

        mission.setTitle(request.title());
        mission.setDescription(request.description());
        mission.setRequiredVolunteers(
                request.requiredVolunteers());
        mission.setStartTime(request.startTime());
        mission.setEndTime(request.endTime());

        return mission;
    }

    // Conversion Entity vers Response DTO
    private VolunteerMissionResponse toResponse(
            VolunteerMission mission) {

        return new VolunteerMissionResponse(
                mission.getId(),
                mission.getEvent().getId(),
                mission.getTitle(),
                mission.getDescription(),
                mission.getRequiredVolunteers(),
                mission.getStartTime(),
                mission.getEndTime()
        );
    }
}
