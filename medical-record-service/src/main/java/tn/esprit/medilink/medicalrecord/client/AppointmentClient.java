package tn.esprit.medilink.medicalrecord.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.Map;

/**
 * Synchronous call to the Appointment &amp; Consultation microservice.
 * Expected fields: id, appointmentId, startedAt, endedAt, summary, status.
 */
@FeignClient(name = "appointment-service", path = "/api/consultations",
        fallbackFactory = AppointmentClientFallbackFactory.class, dismiss404 = true)
public interface AppointmentClient {

    @GetMapping("/{id}")
    Map<String, Object> getConsultationById(@PathVariable("id") Long id);
}
