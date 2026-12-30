package tn.esprit.medilink.medicalrecord.controller;

import tn.esprit.medilink.medicalrecord.dto.MedicalNoteRequest;
import tn.esprit.medilink.medicalrecord.dto.MedicalNoteResponse;
import tn.esprit.medilink.medicalrecord.dto.PageResponse;
import tn.esprit.medilink.medicalrecord.service.MedicalNoteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Medical notes", description = "Doctor notes linked to a record (Record 1-N Note)")
@RestController
@RequestMapping("/api/medical-records")
@RequiredArgsConstructor
public class MedicalNoteController {

    private final MedicalNoteService noteService;

    @GetMapping("/notes")
    public PageResponse<MedicalNoteResponse> searchAll(
            @RequestParam(required = false) Long recordId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long doctorId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        return noteService.search(recordId, search, doctorId, page, size, sortBy, direction);
    }

    @GetMapping("/{recordId}/notes")
    public PageResponse<MedicalNoteResponse> byRecord(
            @PathVariable Long recordId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long doctorId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        return noteService.search(recordId, search, doctorId, page, size, sortBy, direction);
    }

    @GetMapping("/notes/doctor/{doctorId}")
    public List<MedicalNoteResponse> byDoctor(@PathVariable Long doctorId) {
        return noteService.getByDoctor(doctorId);
    }

    @Operation(summary = "Add a note (doctorId / consultationId are checked through OpenFeign)")
    @PostMapping("/{recordId}/notes")
    public ResponseEntity<MedicalNoteResponse> create(@PathVariable Long recordId,
                                                      @Valid @RequestBody MedicalNoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(noteService.create(recordId, request));
    }

    @GetMapping("/notes/{id}")
    public MedicalNoteResponse getById(@PathVariable Long id) {
        return noteService.getById(id);
    }

    @PutMapping("/notes/{id}")
    public MedicalNoteResponse update(@PathVariable Long id, @Valid @RequestBody MedicalNoteRequest request) {
        return noteService.update(id, request);
    }

    @DeleteMapping("/notes/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        noteService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
