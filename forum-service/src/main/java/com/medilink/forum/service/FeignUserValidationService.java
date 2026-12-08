package com.medilink.forum.service;

import com.medilink.forum.client.UserClient;
import com.medilink.forum.dto.UserSummary;
import com.medilink.forum.exception.BusinessRuleException;
import com.medilink.forum.exception.ExternalServiceException;
import feign.FeignException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** Étape 8 : validation via OpenFeign (activée par forum.clients.user-service.validation-enabled=true). */
@Service
@ConditionalOnProperty(prefix = "forum.clients.user-service", name = "validation-enabled", havingValue = "true")
public class FeignUserValidationService implements UserValidationService {

    private final UserClient userClient;

    public FeignUserValidationService(UserClient userClient) {
        this.userClient = userClient;
    }

    @Override
    public void assertUserExists(Long userId) {
        UserSummary user;
        try {
            user = userClient.getUserById(userId);
        } catch (FeignException.NotFound ex) {
            throw new BusinessRuleException("Utilisateur " + userId + " inexistant dans user-service");
        } catch (FeignException ex) {
            throw new ExternalServiceException("user-service indisponible (statut " + ex.status() + ")", ex);
        } catch (RuntimeException ex) {
            // ex. aucune instance "user-service" enregistrée dans Eureka
            throw new ExternalServiceException("user-service injoignable : " + ex.getMessage(), ex);
        }
        if (user != null && !user.estActif()) {
            String etat = user.status() != null ? user.status() : "INACTIVE";
            throw new BusinessRuleException("Utilisateur " + userId + " " + etat + " : action impossible");
        }
    }
}
