package tn.esprit.medilink.medicalrecord.messaging;

import tn.esprit.medilink.medicalrecord.service.MedicalNoteService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Asynchronous consumer: when appointment-service finishes a consultation, a medical note is created
 * automatically in the patient's active record (the record is created if needed).
 * The raw message is parsed here so that it works whatever headers the producer sets.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConsultationEventListener {

    private final ObjectMapper objectMapper;
    private final MedicalNoteService noteService;

    @RabbitListener(queues = "${app.messaging.consultation-completed-queue}")
    public void onConsultationCompleted(Message message) {
        try {
            ConsultationCompletedEvent event =
                    objectMapper.readValue(message.getBody(), ConsultationCompletedEvent.class);
            log.info("Received consultation.completed: {}", event);
            noteService.createFromConsultation(event);
        } catch (Exception e) {
            // Do not requeue a malformed/invalid message forever.
            log.error("Could not process consultation.completed message: {}", e.getMessage());
        }
    }
}
