package tn.esprit.donsang.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import tn.esprit.donsang.entity.GroupeSanguin;

/**
 * Implémentation par défaut tant que medical-record-service n'est pas déployé :
 * permet de démarrer et tester blood-donation-service de façon autonome.
 */
@Service
@ConditionalOnProperty(
        prefix = "blood-donation.clients.medical-record-service",
        name = "validation-enabled",
        havingValue = "false",
        matchIfMissing = true
)
public class NoOpMedicalRecordValidationService implements MedicalRecordValidationService {

    @Override
    public void verifierGroupeSanguin(Long donneurId, GroupeSanguin groupeDeclare) {
        // Pas de vérification distante tant que validation-enabled=false
    }
}
