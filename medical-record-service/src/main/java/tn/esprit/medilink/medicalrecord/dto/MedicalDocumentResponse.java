package tn.esprit.medilink.medicalrecord.dto;

import tn.esprit.medilink.medicalrecord.entity.DocumentType;

import java.time.LocalDateTime;

public record MedicalDocumentResponse(Long id, Long recordId, Long patientId, DocumentType documentType,
                                      String fileName, String storageKey, String contentType, Long fileSize,
                                      LocalDateTime uploadedAt, boolean hasFile) {
}
