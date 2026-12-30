package tn.esprit.donsang.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.donsang.dto.MedicalRecordSummary;

/**
 * S6 : appel synchrone vers medical-record-service pour vérifier le groupe sanguin du donneur.
 * - url vide  -> résolution via Eureka (nom "medical-record-service")
 * - url fixée -> appel direct (ex. http://localhost:8082)
 */
@FeignClient(
        name = "medical-record-service",
        url = "${blood-donation.clients.medical-record-service.url:}"
)
public interface MedicalRecordClient {

    @GetMapping("${blood-donation.clients.medical-record-service.path:/api/medical-records/patient}/{donneurId}")
    MedicalRecordSummary getMedicalRecordByPatientId(@PathVariable("donneurId") Long donneurId);
}
