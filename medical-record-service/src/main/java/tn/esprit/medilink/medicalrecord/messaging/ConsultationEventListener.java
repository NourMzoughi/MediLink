package tn.esprit.medilink.medicalrecord.messaging;

import tn.esprit.medilink.medicalrecord.service.MedicalNoteService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Asynchronous consumer: when appointment-service finishes a consultation, a medical note is created
 * automatically in the patient's active record (the record is created if needed).
 * The raw message is parsed here so that it works whatever headers the producer sets.
 */
@Component
@RequiredArgsConstructor
public class ConsultationEventListener {

    private final ObjectMapper objectMapper;
    private final MedicalNoteService noteService;

    @RabbitListener(queues = "${app.messaging.consultation-completed-queue}")
    public void onConsultationCompleted(Message message) {
        try {
            var envelope = objectMapper.readTree(message.getBody());
            var event = objectMapper.treeToValue(envelope.path("data"), ConsultationCompletedEvent.class);
            if (event == null || event.consultationId() == null || event.patientId() == null || event.doctorId() == null
                    || event.consultationId() <= 0 || event.patientId() <= 0 || event.doctorId() <= 0) {
                throw new org.springframework.amqp.AmqpRejectAndDontRequeueException("Missing consultation identifiers");
            }
            noteService.createFromConsultation(event);
        } catch (java.io.IOException e) {
            throw new org.springframework.amqp.AmqpRejectAndDontRequeueException("Invalid consultation event", e);
        }
    }
}
