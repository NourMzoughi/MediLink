package com.medilink.forum.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** Utilisé tant que user-service n'est pas disponible : aucune vérification distante. */
@Service
@ConditionalOnProperty(prefix = "forum.clients.user-service", name = "validation-enabled",
        havingValue = "false", matchIfMissing = true)
public class NoOpUserValidationService implements UserValidationService {

    @Override
    public void assertUserExists(Long userId) {
        // pas de vérification
    }
}
