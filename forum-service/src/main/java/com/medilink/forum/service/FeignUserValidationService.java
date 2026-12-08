package com.medilink.forum.service;

import com.medilink.forum.client.UserClient;
import com.medilink.forum.dto.UserSummary;
import com.medilink.forum.exception.BusinessRuleException;
import com.medilink.forum.exception.ExternalServiceException;
import feign.FeignException;
import feign.codec.DecodeException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;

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
        if (userId == null || userId <= 0) {
            throw new BusinessRuleException("Identifiant utilisateur invalide");
        }
        UserSummary user;
        try {
            user = userClient.getUserById(userId);
        } catch (DecodeException ex) {
            throw invalidResponse(ex);
        } catch (FeignException ex) {
            if (ex.status() == 404) {
                throw new BusinessRuleException("Utilisateur " + userId + " inexistant dans user-service");
            }
            if (ex.status() == 408 || ex.status() == 504 || timedOut(ex)) {
                throw new ExternalServiceException(HttpStatus.GATEWAY_TIMEOUT,
                        "Délai du service Utilisateur dépassé", ex);
            }
            if (ex.status() == -1 || ex.status() == 429 || ex.status() >= 500) {
                throw new ExternalServiceException(HttpStatus.SERVICE_UNAVAILABLE,
                        "user-service indisponible (statut " + ex.status() + ")", ex);
            }
            throw invalidResponse(ex);
        } catch (RuntimeException ex) {
            if (timedOut(ex)) {
                throw new ExternalServiceException(HttpStatus.GATEWAY_TIMEOUT,
                        "Délai du service Utilisateur dépassé", ex);
            }
            // ex. aucune instance "user-service" enregistrée dans Eureka
            throw new ExternalServiceException(HttpStatus.SERVICE_UNAVAILABLE,
                    "user-service injoignable : " + ex.getMessage(), ex);
        }

        if (user == null || user.id() == null || !user.id().equals(userId) || user.role() == null || user.status() == null) {
            throw invalidResponse(null);
        }

        if (user.status() == UserSummary.Status.INACTIVE) {
            throw new BusinessRuleException("Utilisateur " + userId + " inactif : action impossible");
        }
        if (user.status() == UserSummary.Status.SUSPENDED) {
            throw new BusinessRuleException("Utilisateur " + userId + " suspendu : action impossible");
        }
        if (user.status() != UserSummary.Status.ACTIVE) {
            throw invalidResponse(null);
        }
    }

    private static boolean timedOut(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SocketTimeoutException || cause instanceof HttpTimeoutException) {
                return true;
            }
        }
        return false;
    }

    private static ExternalServiceException invalidResponse(Throwable cause) {
        return new ExternalServiceException(HttpStatus.BAD_GATEWAY,
                "Réponse du service Utilisateur incomplète ou invalide", cause);
    }
}
