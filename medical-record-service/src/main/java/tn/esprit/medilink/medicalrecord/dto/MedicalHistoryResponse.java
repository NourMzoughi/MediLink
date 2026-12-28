package tn.esprit.medilink.medicalrecord.dto;

import java.time.LocalDate;

public record MedicalHistoryResponse(Long id, Long recordId, Long patientId, String conditionName,
                                     String description, LocalDate diagnosedAt) {
}
