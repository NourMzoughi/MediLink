package tn.esprit.donsang.service;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import tn.esprit.donsang.client.MedicalRecordClient;
import tn.esprit.donsang.dto.MedicalRecordSummary;
import tn.esprit.donsang.entity.GroupeSanguin;
import tn.esprit.donsang.exception.BusinessException;
import tn.esprit.donsang.exception.ExternalServiceException;

/**
 * S6 : implémentation OpenFeign active lorsque
 * blood-donation.clients.medical-record-service.validation-enabled=true.
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(
        prefix = "blood-donation.clients.medical-record-service",
        name = "validation-enabled",
        havingValue = "true"
)
public class FeignMedicalRecordValidationService implements MedicalRecordValidationService {

    private final MedicalRecordClient medicalRecordClient;

    @Override
    public void verifierGroupeSanguin(Long donneurId, GroupeSanguin groupeDeclare) {
        MedicalRecordSummary dossier;
        try {
            dossier = medicalRecordClient.getMedicalRecordByPatientId(donneurId);
        } catch (FeignException.NotFound ex) {
            throw new BusinessException("Aucun dossier médical trouvé pour le donneur " + donneurId);
        } catch (FeignException ex) {
            throw new ExternalServiceException(
                    "medical-record-service indisponible (statut " + ex.status() + ")", ex);
        } catch (RuntimeException ex) {
            throw new ExternalServiceException(
                    "medical-record-service injoignable : " + ex.getMessage(), ex);
        }

        if (dossier == null) {
            throw new BusinessException("Dossier médical vide pour le donneur " + donneurId);
        }

        dossier.resolveGroupeSanguin().ifPresent(groupeDossier -> {
            if (groupeDossier != groupeDeclare) {
                throw new BusinessException("Le groupe sanguin déclaré (" + groupeDeclare
                        + ") ne correspond pas au dossier médical (" + groupeDossier + ")");
            }
        });
    }
}
