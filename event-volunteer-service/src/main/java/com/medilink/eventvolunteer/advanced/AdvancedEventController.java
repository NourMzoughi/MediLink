package com.medilink.eventvolunteer.advanced;

import com.medilink.eventvolunteer.config.Identity;
import com.medilink.eventvolunteer.exception.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;

import static com.medilink.eventvolunteer.advanced.SearchService.Resource.*;

@ApiResponse(responseCode="500", description="Erreur interne", content=@Content(mediaType="application/json", schema=@Schema(implementation=ApiError.class)))
@RestController
@RequestMapping("/api")
public class AdvancedEventController {
    private final SearchService search;
    private final Identity identity;
    private final EventAnalytics analytics;
    private final EventReports reports;

    public AdvancedEventController(SearchService search, Identity identity, EventAnalytics analytics, EventReports reports) {
        this.search=search; this.identity=identity; this.analytics=analytics; this.reports=reports;
    }

    @Operation(summary="Rechercher les événements")
    @GetMapping("/events/search")
    @PreAuthorize("hasAnyRole('ADMIN','PATIENT','DOCTOR','VOLUNTEER') and @identity.active()")
    public SearchPage events(@ModelAttribute SearchFilter filter) { return find(EVENTS,filter); }
    @Operation(summary="Rechercher les missions")
    @GetMapping("/missions/search")
    @PreAuthorize("hasAnyRole('ADMIN','VOLUNTEER') and @identity.active()")
    public SearchPage missions(@ModelAttribute SearchFilter filter) { return find(MISSIONS,filter); }
    @Operation(summary="Rechercher les inscriptions autorisées")
    @GetMapping("/registrations/search")
    @PreAuthorize("hasAnyRole('ADMIN','PATIENT','VOLUNTEER') and @identity.active()")
    public SearchPage registrations(@ModelAttribute SearchFilter filter) { return find(REGISTRATIONS,filter); }
    @Operation(summary="Rechercher les candidatures autorisées")
    @GetMapping("/applications/search")
    @PreAuthorize("hasAnyRole('ADMIN','VOLUNTEER') and @identity.active()")
    public SearchPage applications(@ModelAttribute SearchFilter filter) { return find(APPLICATIONS,filter); }

    private SearchPage find(SearchService.Resource resource, SearchFilter filter) {
        return search.search(resource,filter,identity.isAdmin(),identity.userId());
    }

    @Operation(summary="Statistiques administrateur")
    @GetMapping("/events/statistics")
    @PreAuthorize("hasRole('ADMIN') and @identity.active()")
    public EventAnalytics.Report statistics(@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate startDate,
                                           @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return analytics.report(startDate,endDate);
    }

    @Operation(summary="Exporter les événements")
    @GetMapping("/events/export")
    @PreAuthorize("hasRole('ADMIN') and @identity.active()")
    public ResponseEntity<byte[]> eventsExport(@ModelAttribute SearchFilter filter,@RequestParam(defaultValue="pdf") String format) {
        return export(EVENTS,filter,format);
    }
    @Operation(summary="Exporter les missions")
    @GetMapping("/missions/export")
    @PreAuthorize("hasRole('ADMIN') and @identity.active()")
    public ResponseEntity<byte[]> missionsExport(@ModelAttribute SearchFilter filter,@RequestParam(defaultValue="pdf") String format) {
        return export(MISSIONS,filter,format);
    }
    @Operation(summary="Exporter les inscriptions autorisées")
    @GetMapping("/registrations/export")
    @PreAuthorize("hasAnyRole('ADMIN','PATIENT','VOLUNTEER') and @identity.active()")
    public ResponseEntity<byte[]> registrationsExport(@ModelAttribute SearchFilter filter,@RequestParam(defaultValue="pdf") String format) {
        return export(REGISTRATIONS,filter,format);
    }
    @Operation(summary="Exporter les candidatures autorisées")
    @GetMapping("/applications/export")
    @PreAuthorize("hasAnyRole('ADMIN','VOLUNTEER') and @identity.active()")
    public ResponseEntity<byte[]> applicationsExport(@ModelAttribute SearchFilter filter,@RequestParam(defaultValue="pdf") String format) {
        return export(APPLICATIONS,filter,format);
    }
    @Operation(summary="Exporter la fiche événement")
    @GetMapping("/events/{id}/export")
    @PreAuthorize("hasRole('ADMIN') and @identity.active()")
    public ResponseEntity<byte[]> eventExport(@PathVariable long id,@RequestParam(defaultValue="pdf") String format) {
        return reports.detail(id,format);
    }
    @Operation(summary="Exporter le rapport statistique")
    @GetMapping("/events/statistics/export")
    @PreAuthorize("hasRole('ADMIN') and @identity.active()")
    public ResponseEntity<byte[]> statisticsExport(@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue="pdf") String format) {
        return reports.statistics(analytics.report(startDate,endDate),startDate,endDate,format);
    }

    private ResponseEntity<byte[]> export(SearchService.Resource resource, SearchFilter filter, String format) {
        return reports.export(resource,filter,identity.isAdmin(),identity.userId(),format);
    }
}
