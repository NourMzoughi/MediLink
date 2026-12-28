package tn.esprit.medilink.medicalrecord.messaging;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Event published on the "medilink.events" topic exchange.
 * Routing keys: medical-record.created, medical-record.status-changed, medical-document.uploaded, medical-note.added
 */
public record MedicalEvent(String type, Long recordId, Long patientId, Map<String, Object> data,
                           LocalDateTime occurredAt) {
}
