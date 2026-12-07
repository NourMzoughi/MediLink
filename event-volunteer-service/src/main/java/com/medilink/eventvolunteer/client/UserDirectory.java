package com.medilink.eventvolunteer.client;

import com.medilink.eventvolunteer.exception.UserDirectoryException;
import feign.FeignException;
import feign.codec.DecodeException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;

@Component
public class UserDirectory {

    private final UserClient client;

    public UserDirectory(UserClient client) {
        this.client = client;
    }

    public void requireActive(long id) {
        UserSummary user;
        try {
            user = client.findById(id);
        } catch (DecodeException ex) {
            throw invalidResponse();
        } catch (FeignException ex) {
            if (ex.status() == 404) {
                throw new UserDirectoryException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Utilisateur introuvable");
            }
            if (ex.status() == 408 || ex.status() == 504 || timedOut(ex)) {
                throw new UserDirectoryException(HttpStatus.GATEWAY_TIMEOUT, "USER_SERVICE_TIMEOUT",
                        "Délai du service Utilisateur dépassé");
            }
            if (ex.status() == -1 || ex.status() == 429 || ex.status() >= 500) {
                throw new UserDirectoryException(HttpStatus.SERVICE_UNAVAILABLE, "USER_SERVICE_UNAVAILABLE",
                        "Service Utilisateur indisponible");
            }
            throw invalidResponse();
        }
        if (user == null || user.id() == null || user.id() != id || user.status() == null) {
            throw invalidResponse();
        }
        if (user.status() != UserSummary.Status.ACTIVE) {
            throw new UserDirectoryException(HttpStatus.CONFLICT, "USER_INACTIVE", "Utilisateur inactif");
        }
    }

    private boolean timedOut(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SocketTimeoutException || cause instanceof HttpTimeoutException) {
                return true;
            }
        }
        return false;
    }

    private UserDirectoryException invalidResponse() {
        return new UserDirectoryException(HttpStatus.BAD_GATEWAY, "USER_SERVICE_INVALID_RESPONSE",
                "Réponse du service Utilisateur invalide");
    }
}
