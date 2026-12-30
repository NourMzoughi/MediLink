package tn.esprit.medilink.medicalrecord.controller;

import tn.esprit.medilink.medicalrecord.dto.MedicalHistoryRequest;
import tn.esprit.medilink.medicalrecord.dto.MedicalHistoryResponse;
import tn.esprit.medilink.medicalrecord.dto.PageResponse;
import tn.esprit.medilink.medicalrecord.service.MedicalHistoryService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@Tag(name = "Medical history", description = "Antecedents linked to a medical record (Record 1-N History)")
@RestController
@RequestMapping("/api/medical-records")
@RequiredArgsConstructor
public class MedicalHistoryController {

    private final MedicalHistoryService historyService;

    @GetMapping("/histories")
    public PageResponse<MedicalHistoryResponse> searchAll(
            @RequestParam(required = false) Long recordId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "diagnosedAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        return historyService.search(recordId, search, from, to, page, size, sortBy, direction);
    }

    @GetMapping("/{recordId}/histories")
    public PageResponse<MedicalHistoryResponse> byRecord(
            @PathVariable Long recordId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(defaultValue = "diagnosedAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        return historyService.search(recordId, search, null, null, page, size, sortBy, direction);
    }

    @PostMapping("/{recordId}/histories")
    public ResponseEntity<MedicalHistoryResponse> create(@PathVariable Long recordId,
                                                         @Valid @RequestBody MedicalHistoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(historyService.create(recordId, request));
    }

    @GetMapping("/histories/{id}")
    public MedicalHistoryResponse getById(@PathVariable Long id) {
        return historyService.getById(id);
    }

    @PutMapping("/histories/{id}")
    public MedicalHistoryResponse update(@PathVariable Long id, @Valid @RequestBody MedicalHistoryRequest request) {
        return historyService.update(id, request);
    }

    @DeleteMapping("/histories/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        historyService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
