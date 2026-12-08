package tn.esprit.donsang.service;

/**
 * Vérifie via user-service que le donneur existe et que son compte est actif.
 */
public interface UserValidationService {

    void verifierDonneur(Long donneurId);
}
