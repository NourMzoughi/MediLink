package tn.esprit.medilink.medicalrecord.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record MedicalHistoryRequest(
        @NotBlank(message = "conditionName is required") @Size(max = 150) String conditionName,
        @Size(max = 2000) String description,
        @PastOrPresent(message = "diagnosedAt cannot be in the future") LocalDate diagnosedAt) {
}
