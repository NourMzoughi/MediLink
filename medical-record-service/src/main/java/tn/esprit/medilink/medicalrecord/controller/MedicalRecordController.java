package tn.esprit.medilink.medicalrecord.controller;

import tn.esprit.medilink.medicalrecord.dto.*;
import tn.esprit.medilink.medicalrecord.entity.RecordStatus;
import tn.esprit.medilink.medicalrecord.export.ExportService;
import tn.esprit.medilink.medicalrecord.service.MedicalRecordService;
import tn.esprit.medilink.medicalrecord.service.StatisticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Tag(name = "Medical records", description = "CRUD, dynamic search/sort, exports and statistics")
@RestController
@RequestMapping("/api/medical-records")
@RequiredArgsConstructor
public class MedicalRecordController {

    private final MedicalRecordService recordService;
    private final StatisticsService statisticsService;
    private final ExportService exportService;

    @Operation(summary = "Search records (search matches id, patientId, status, conditions, file names, notes)")
    @GetMapping
    public PageResponse<MedicalRecordResponse> search(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) RecordStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long patientId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        return recordService.search(search, status, from, to, patientId, page, size, sortBy, direction);
    }

    @GetMapping("/{id}")
    public MedicalRecordResponse getById(@PathVariable Long id) {
        return recordService.getById(id);
    }

    @Operation(summary = "Full record with histories, documents, notes and patient info (OpenFeign → user-service)")
    @GetMapping("/{id}/details")
    public MedicalRecordDetailsResponse getDetails(@PathVariable Long id) {
        return recordService.getDetails(id);
    }

    @GetMapping("/patient/{patientId}")
    public List<MedicalRecordResponse> getByPatient(@PathVariable Long patientId) {
        return recordService.getByPatient(patientId);
    }

    @PostMapping
    public ResponseEntity<MedicalRecordResponse> create(@Valid @RequestBody MedicalRecordRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(recordService.create(request));
    }

    @PutMapping("/{id}")
    public MedicalRecordResponse update(@PathVariable Long id, @Valid @RequestBody MedicalRecordRequest request) {
        return recordService.update(id, request);
    }

    @PatchMapping("/{id}/status")
    public MedicalRecordResponse updateStatus(@PathVariable Long id, @Valid @RequestBody StatusUpdateRequest request) {
        return recordService.updateStatus(id, request.status());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        recordService.delete(id);
        return ResponseEntity.noContent().build();
    }

    // ---------------------------------------------------------------- statistics

    @Operation(summary = "Statistics computed from records, histories, documents and notes")
    @GetMapping("/stats")
    public StatsResponse stats() {
        return statisticsService.compute();
    }

    // ---------------------------------------------------------------- exports

    @Operation(summary = "Export the (filtered + sorted) list of records as PDF")
    @GetMapping("/export/pdf")
    public ResponseEntity<byte[]> exportPdf(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) RecordStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        var rows = recordService.searchAll(search, status, from, to, sortBy, direction);
        byte[] pdf = exportService.recordsToPdf(rows, describe(search, status, from, to));
        return file(pdf, "medical-records.pdf", MediaType.APPLICATION_PDF);
    }

    @Operation(summary = "Export the (filtered + sorted) list of records as Excel (.xlsx)")
    @GetMapping("/export/excel")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) RecordStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        var rows = recordService.searchAll(search, status, from, to, sortBy, direction);
        return file(exportService.recordsToExcel(rows), "medical-records.xlsx",
                MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
    }

    @Operation(summary = "Export one full medical record (history, documents, notes) as PDF")
    @GetMapping("/{id}/export/pdf")
    public ResponseEntity<byte[]> exportRecordPdf(@PathVariable Long id) {
        byte[] pdf = exportService.recordDetailsToPdf(recordService.getDetails(id));
        return file(pdf, "medical-record-" + id + ".pdf", MediaType.APPLICATION_PDF);
    }

    private static ResponseEntity<byte[]> file(byte[] content, String name, MediaType type) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
                .contentType(type)
                .body(content);
    }

    private static String describe(String search, RecordStatus status, LocalDate from, LocalDate to) {
        List<String> parts = new ArrayList<>();
        if (search != null && !search.isBlank()) parts.add("search = \"" + search + "\"");
        if (status != null) parts.add("status = " + status);
        if (from != null) parts.add("from " + from.format(DateTimeFormatter.ISO_DATE));
        if (to != null) parts.add("to " + to.format(DateTimeFormatter.ISO_DATE));
        return parts.isEmpty() ? "All records" : "Filters: " + String.join(", ", parts);
    }
}
