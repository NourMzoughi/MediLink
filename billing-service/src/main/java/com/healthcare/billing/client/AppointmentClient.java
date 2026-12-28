package com.healthcare.billing.client;
import java.util.Map;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;
@FeignClient(name="rdv-consultation-service")
public interface AppointmentClient {
    @GetMapping("/api/consultations/{id}/reference")
    Map<String,Object> find(@PathVariable("id") Long id, @RequestHeader("X-Billing-Patient-Id") Long patientId, @RequestHeader("X-Directory-Key") String key);
}
