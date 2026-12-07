package tn.esprit.donsang.service;

import feign.FeignException;
import feign.Request;
import feign.RequestTemplate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.donsang.client.MedicalRecordClient;
import tn.esprit.donsang.dto.MedicalRecordSummary;
import tn.esprit.donsang.entity.*;
import tn.esprit.donsang.exception.BusinessException;
import tn.esprit.donsang.exception.ExternalServiceException;
import tn.esprit.donsang.repository.DonRepository;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DonServiceTest {

    @Mock
    private DonRepository donRepository;

    @Mock
    private CampagneSanteService campagneService;

    @Mock
    private MedicalRecordValidationService medicalRecordValidationService;

    @Mock
    private MedicalRecordClient medicalRecordClient;

    @InjectMocks
    private DonService donService;

    @Test
    void enregistrerDon_valide_enregistreAvecValeursParDefaut() {
        CampagneSante campagne = CampagneSante.builder()
                .id(1L)
                .titre("Collecte ESPRIT")
                .type(TypeCampagne.DON_DE_SANG)
                .statut(StatutCampagne.EN_COURS)
                .build();
        Don don = Don.builder().donneurId(10L).groupeSanguin(GroupeSanguin.O_POSITIF).build();

        when(campagneService.findById(1L)).thenReturn(campagne);
        when(donRepository.findFirstByDonneurIdAndStatutOrderByDateDonDesc(10L, StatutDon.EFFECTUE))
                .thenReturn(Optional.empty());
        when(donRepository.save(any(Don.class))).thenAnswer(inv -> {
            Don saved = inv.getArgument(0);
            saved.setId(99L);
            return saved;
        });

        Don result = donService.enregistrerDon(1L, don);

        assertThat(result.getId()).isEqualTo(99L);
        assertThat(result.getQuantiteMl()).isEqualTo(450);
        assertThat(result.getStatut()).isEqualTo(StatutDon.EFFECTUE);
        assertThat(result.getDateDon()).isEqualTo(LocalDate.now());
        verify(medicalRecordValidationService).verifierGroupeSanguin(10L, GroupeSanguin.O_POSITIF);
    }

    @Test
    void enregistrerDon_delaiInferieur56Jours_refuse() {
        CampagneSante campagne = CampagneSante.builder()
                .id(1L)
                .type(TypeCampagne.DON_DE_SANG)
                .statut(StatutCampagne.EN_COURS)
                .build();
        Don precedent = Don.builder().dateDon(LocalDate.now().minusDays(20)).statut(StatutDon.EFFECTUE).build();
        Don nouveau = Don.builder().donneurId(10L).groupeSanguin(GroupeSanguin.A_POSITIF).build();

        when(campagneService.findById(1L)).thenReturn(campagne);
        when(donRepository.findFirstByDonneurIdAndStatutOrderByDateDonDesc(10L, StatutDon.EFFECTUE))
                .thenReturn(Optional.of(precedent));

        assertThatThrownBy(() -> donService.enregistrerDon(1L, nouveau))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("56");
    }

    @Test
    void feignValidation_groupeDifferent_lanceBusinessException() {
        FeignMedicalRecordValidationService validator = new FeignMedicalRecordValidationService(medicalRecordClient);
        when(medicalRecordClient.getMedicalRecordByPatientId(5L))
                .thenReturn(new MedicalRecordSummary(1L, 5L, "A-", null, null));

        assertThatThrownBy(() -> validator.verifierGroupeSanguin(5L, GroupeSanguin.O_POSITIF))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ne correspond pas");
    }

    @Test
    void feignValidation_serviceIndisponible_lanceExternalServiceException() {
        FeignMedicalRecordValidationService validator = new FeignMedicalRecordValidationService(medicalRecordClient);
        Request req = Request.create(Request.HttpMethod.GET, "/api/medical-records/patient/5",
                Map.of(), null, StandardCharsets.UTF_8, new RequestTemplate());
        when(medicalRecordClient.getMedicalRecordByPatientId(5L))
                .thenThrow(new FeignException.ServiceUnavailable("down", req, null, null));

        assertThatThrownBy(() -> validator.verifierGroupeSanguin(5L, GroupeSanguin.O_POSITIF))
                .isInstanceOf(ExternalServiceException.class);
    }
}
