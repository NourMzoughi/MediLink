package tn.esprit.medilink.medicalrecord.dto;

import tn.esprit.medilink.medicalrecord.entity.RecordStatus;

import java.time.LocalDateTime;
import java.util.List;

/** The "join" view: a record with all its children and the patient info from user-service. */
public record MedicalRecordDetailsResponse(
        Long id,
        Long patientId,
        PersonInfo patient,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        RecordStatus status,
        List<MedicalHistoryResponse> histories,
        List<MedicalDocumentResponse> documents,
        List<MedicalNoteResponse> notes) {
}
