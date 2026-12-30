package tn.esprit.medilink.medicalrecord.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Contract expected from appointment-service on routing key "consultation.completed".
 * Payload in the RDV envelope data field. The diagnosis becomes the note summary.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ConsultationCompletedEvent(Long consultationId, Long appointmentId, Long patientId, Long doctorId,
                                         @com.fasterxml.jackson.annotation.JsonAlias("diagnosis") String summary) {
}
