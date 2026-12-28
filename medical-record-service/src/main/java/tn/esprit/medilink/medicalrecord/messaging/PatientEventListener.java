package tn.esprit.medilink.medicalrecord.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.esprit.medilink.medicalrecord.service.MedicalRecordService;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class PatientEventListener {
    private final ObjectMapper mapper;
    private final MedicalRecordService records;

    @RabbitListener(queues = "${app.messaging.patient-created-queue}", concurrency = "1")
    public void receive(Message message) {
        try {
            var profile = mapper.readTree(message.getBody());
            if (!"PATIENT".equals(profile.path("role").asText())) return;
            var id = profile.path("userId");
            if (!id.isIntegralNumber() || !id.canConvertToLong() || id.longValue() <= 0) {
                throw new AmqpRejectAndDontRequeueException("Invalid patientId");
            }
            records.onPatientCreated(id.longValue());
        } catch (IOException e) {
            throw new AmqpRejectAndDontRequeueException("Invalid User profile event JSON", e);
        }
    }
}
