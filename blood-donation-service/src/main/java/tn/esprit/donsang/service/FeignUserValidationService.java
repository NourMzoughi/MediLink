package tn.esprit.donsang.service;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import tn.esprit.donsang.client.UserClient;
import tn.esprit.donsang.dto.UserSummary;
import tn.esprit.donsang.exception.BusinessException;
import tn.esprit.donsang.exception.ExternalServiceException;

/**
 * Implémentation OpenFeign active lorsque
 * blood-donation.clients.user-service.validation-enabled=true.
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(
        prefix = "blood-donation.clients.user-service",
        name = "validation-enabled",
        havingValue = "true"
)
public class FeignUserValidationService implements UserValidationService {

    private final UserClient userClient;

    @Override
    public void verifierDonneur(Long donneurId) {
        UserSummary utilisateur;
        try {
            utilisateur = userClient.getUserById(donneurId);
        } catch (FeignException.NotFound ex) {
            throw new BusinessException("Le donneur " + donneurId + " n'existe pas dans user-service");
        } catch (FeignException ex) {
            throw new ExternalServiceException(
                    "user-service indisponible (statut " + ex.status() + ")", ex);
        } catch (RuntimeException ex) {
            throw new ExternalServiceException("user-service injoignable : " + ex.getMessage(), ex);
        }

        if (utilisateur == null) {
            throw new BusinessException("Le donneur " + donneurId + " n'existe pas dans user-service");
        }
        if (!utilisateur.estActif()) {
            throw new BusinessException("Le compte du donneur " + donneurId
                    + " n'est pas actif (statut " + utilisateur.status() + ")");
        }
    }
}
