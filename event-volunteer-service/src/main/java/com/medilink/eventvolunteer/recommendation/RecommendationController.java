package com.medilink.eventvolunteer.recommendation;

import com.medilink.eventvolunteer.config.Identity;
import com.medilink.eventvolunteer.exception.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/missions")
@PreAuthorize("hasRole('VOLUNTEER') and @identity.active()")
@ApiResponse(responseCode="500",description="Erreur interne",content=@Content(mediaType="application/json",schema=@Schema(implementation=ApiError.class)))
public class RecommendationController {
    public record PreferenceState(VolunteerPreferences preferences,boolean saved,boolean aiAvailable) {}
    public record GenerationRequest(boolean consent) {}
    public record AvailabilityRequest(java.util.List<Long> missionIds) {}
    private final Identity identity;
    private final PreferencesService preferences;
    private final MissionRecommendationService recommendations;
    private final GroqRecommendationClient groq;

    public RecommendationController(Identity identity,PreferencesService preferences,MissionRecommendationService recommendations,GroqRecommendationClient groq) {
        this.identity=identity;this.preferences=preferences;this.recommendations=recommendations;this.groq=groq;
    }

    @Operation(summary="Consulter ses préférences de bénévolat")
    @GetMapping("/preferences")
    public PreferenceState preferences(@AuthenticationPrincipal Jwt jwt) {
        var saved=preferences.find(jwt.getSubject());
        return new PreferenceState(saved.orElseGet(()->preferences.suggested(identity.userId())),saved.isPresent(),groq.available());
    }

    @Operation(summary="Enregistrer ses préférences de bénévolat")
    @PutMapping("/preferences")
    public PreferenceState save(@AuthenticationPrincipal Jwt jwt,@RequestBody VolunteerPreferences input) {
        return new PreferenceState(preferences.save(jwt.getSubject(),input),true,groq.available());
    }

    @Operation(summary="Générer des recommandations de missions personnalisées")
    @PostMapping("/recommendations")
    public MissionRecommendationService.Result recommend(@AuthenticationPrincipal Jwt jwt,@RequestBody GenerationRequest request) {
        return recommendations.generate(jwt.getSubject(),identity.userId(),request.consent());
    }

    @Operation(summary="Actualiser la disponibilité de missions sans appel IA")
    @PostMapping("/recommendations/availability")
    public java.util.List<EligibleMissions.Mission> availability(@AuthenticationPrincipal Jwt jwt,@RequestBody AvailabilityRequest request) {
        return recommendations.availability(jwt.getSubject(),identity.userId(),request.missionIds());
    }
}
