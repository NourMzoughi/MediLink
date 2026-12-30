package com.medilink.forum.service;

/** Vérifie qu'un identifiant d'utilisateur (auteur / signaleur) existe dans user-service. */
public interface UserValidationService {

    void assertUserExists(Long userId);
}
