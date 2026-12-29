package tn.esprit.medilink.medicalrecord.controller;

import tn.esprit.medilink.medicalrecord.dto.MedicalDocumentRequest;
import tn.esprit.medilink.medicalrecord.dto.MedicalDocumentResponse;
import tn.esprit.medilink.medicalrecord.dto.PageResponse;
import tn.esprit.medilink.medicalrecord.entity.DocumentType;
import tn.esprit.medilink.medicalrecord.service.MedicalDocumentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "Medical documents", description = "Documents linked to a medical record (Record 1-N Document)")
@RestController
@RequestMapping("/api/medical-records")
@RequiredArgsConstructor
public class MedicalDocumentController {

    private final MedicalDocumentService documentService;

    @GetMapping("/documents")
    public PageResponse<MedicalDocumentResponse> searchAll(
            @RequestParam(required = false) Long recordId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) DocumentType type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "uploadedAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        return documentService.search(recordId, search, type, page, size, sortBy, direction);
    }

    @GetMapping("/{recordId}/documents")
    public PageResponse<MedicalDocumentResponse> byRecord(
            @PathVariable Long recordId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) DocumentType type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(defaultValue = "uploadedAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        return documentService.search(recordId, search, type, page, size, sortBy, direction);
    }

    @GetMapping("/documents/patient/{patientId}")
    public List<MedicalDocumentResponse> byPatient(@PathVariable Long patientId) {
        return documentService.getByPatient(patientId);
    }

    @Operation(summary = "Create a document entry without file (metadata only)")
    @PostMapping("/{recordId}/documents")
    public ResponseEntity<MedicalDocumentResponse> create(@PathVariable Long recordId,
                                                          @Valid @RequestBody MedicalDocumentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(documentService.create(recordId, request));
    }

    @Operation(summary = "Upload a file (pdf, png, jpg, txt, doc, docx - max 10MB) into a record")
    @PostMapping(value = "/{recordId}/documents/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MedicalDocumentResponse> upload(@PathVariable Long recordId,
                                                          @RequestPart("file") MultipartFile file,
                                                          @RequestParam(required = false) DocumentType documentType,
                                                          @RequestParam(required = false) String fileName) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(documentService.upload(recordId, file, documentType, fileName));
    }

    @GetMapping("/documents/{id}")
    public MedicalDocumentResponse getById(@PathVariable Long id) {
        return documentService.getById(id);
    }

    @PutMapping("/documents/{id}")
    public MedicalDocumentResponse update(@PathVariable Long id, @Valid @RequestBody MedicalDocumentRequest request) {
        return documentService.update(id, request);
    }

    @PutMapping(value = "/documents/{id}/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MedicalDocumentResponse replaceFile(@PathVariable Long id, @RequestPart("file") MultipartFile file) {
        return documentService.replaceFile(id, file);
    }

    @GetMapping("/documents/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable Long id) {
        MedicalDocumentService.DownloadableFile f = documentService.download(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(f.fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(f.resource());
    }

    @DeleteMapping("/documents/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        documentService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
