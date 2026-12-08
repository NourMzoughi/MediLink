package tn.esprit.donsang.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Implémentation par défaut : permet de démarrer et tester blood-donation-service
 * sans que user-service soit lancé.
 */
@Service
@ConditionalOnProperty(
        prefix = "blood-donation.clients.user-service",
        name = "validation-enabled",
        havingValue = "false",
        matchIfMissing = true
)
public class NoOpUserValidationService implements UserValidationService {

    @Override
    public void verifierDonneur(Long donneurId) {
        // Pas de vérification distante tant que validation-enabled=false
    }
}
