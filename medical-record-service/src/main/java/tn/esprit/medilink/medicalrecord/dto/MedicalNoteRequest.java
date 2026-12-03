package tn.esprit.medilink.medicalrecord.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record MedicalNoteRequest(
        @Positive Long consultationId,
        @NotNull(message = "doctorId is required") @Positive Long doctorId,
        @NotBlank(message = "content is required") @Size(max = 4000) String content) {
}
