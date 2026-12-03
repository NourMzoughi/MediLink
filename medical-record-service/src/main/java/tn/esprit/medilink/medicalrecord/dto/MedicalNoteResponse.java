package tn.esprit.medilink.medicalrecord.dto;

import java.time.LocalDateTime;

public record MedicalNoteResponse(Long id, Long recordId, Long patientId, Long consultationId, Long doctorId,
                                  String content, LocalDateTime createdAt) {
}
