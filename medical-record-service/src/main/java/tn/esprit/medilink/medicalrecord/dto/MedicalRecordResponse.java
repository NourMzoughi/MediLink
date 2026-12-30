package tn.esprit.medilink.medicalrecord.dto;

import tn.esprit.medilink.medicalrecord.entity.RecordStatus;

import java.time.LocalDateTime;

public record MedicalRecordResponse(
        Long id,
        Long patientId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        RecordStatus status,
        int historyCount,
        int documentCount,
        int noteCount) {
}
