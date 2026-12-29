package tn.esprit.donsang.service;

import tn.esprit.donsang.entity.GroupeSanguin;

/**
 * S6 : vérifie via le service Dossier médical que le donneur existe et que son groupe sanguin correspond.
 */
public interface MedicalRecordValidationService {

    void verifierGroupeSanguin(Long donneurId, GroupeSanguin groupeDeclare);
}
