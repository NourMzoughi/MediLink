package tn.esprit.medilink.medicalrecord.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import tn.esprit.medilink.medicalrecord.service.MedicalNoteService;
import tn.esprit.medilink.medicalrecord.service.MedicalRecordService;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class TeamEventsTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final MedicalRecordService records = mock(MedicalRecordService.class);
    private final MedicalNoteService notes = mock(MedicalNoteService.class);

    private Message message(String json) {
        return new Message(json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void onlyPatientProfilesCreateRecords() {
        var listener = new PatientEventListener(mapper, records);
        listener.receive(message("""
            {"userId":45,"role":"DOCTOR"}
            """));
        listener.receive(message("""
            {"userId":46,"role":"PATIENT","schemaVersion":1}
            """));
        verify(records, only()).onPatientCreated(46L);
    }

    @Test
    void readsNestedRdvPayload() {
        var listener = new ConsultationEventListener(mapper, notes);
        listener.onConsultationCompleted(message("""
            {"event":"consultation.completed","data":{"consultationId":71,"appointmentId":19,
             "patientId":5,"doctorId":7,"diagnosis":"Test","prescription":"Demo"}}
            """));
        verify(notes).createFromConsultation(new ConsultationCompletedEvent(71L,19L,5L,7L,"Test"));
    }

    @Test
    void invalidEventsAreNotRequeued() {
        var users = new PatientEventListener(mapper, records);
        var rdv = new ConsultationEventListener(mapper, notes);
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> users.receive(message("""
            {"role":"PATIENT","userId":-1}
            """)));
        assertThrows(AmqpRejectAndDontRequeueException.class,
            () -> rdv.onConsultationCompleted(message("{}")));
        verifyNoInteractions(records, notes);
    }
}
