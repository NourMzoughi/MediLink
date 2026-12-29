package tn.esprit.medilink.medicalrecord.dto;

import tn.esprit.medilink.medicalrecord.entity.RecordStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record MedicalRecordRequest(
        @NotNull(message = "patientId is required") @Positive Long patientId,
        RecordStatus status) {
}
