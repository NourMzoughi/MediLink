package tn.esprit.medilink.medicalrecord.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Contract expected from appointment-service on routing key "consultation.completed".
 * Example: {"consultationId":12,"appointmentId":5,"patientId":3,"doctorId":7,"summary":"Follow-up OK"}
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ConsultationCompletedEvent(Long consultationId, Long appointmentId, Long patientId, Long doctorId,
                                         String summary) {
}
