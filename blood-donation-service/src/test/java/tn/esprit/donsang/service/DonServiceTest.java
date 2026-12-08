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
import tn.esprit.donsang.client.UserClient;
import tn.esprit.donsang.dto.MedicalRecordSummary;
import tn.esprit.donsang.dto.UserSummary;
import tn.esprit.donsang.entity.*;
import tn.esprit.donsang.exception.BusinessException;
import tn.esprit.donsang.exception.ExternalServiceException;
import tn.esprit.donsang.repository.DonRepository;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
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
    private UserValidationService userValidationService;

    @Mock
    private MedicalRecordClient medicalRecordClient;

    @Mock
    private UserClient userClient;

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
        verify(userValidationService).verifierDonneur(10L);
        verify(medicalRecordValidationService).verifierGroupeSanguin(10L, GroupeSanguin.O_POSITIF);
    }

    @Test
    void enregistrerDon_donneurRefuseParUserService_neSauvegardePas() {
        CampagneSante campagne = CampagneSante.builder()
                .id(1L)
                .type(TypeCampagne.DON_DE_SANG)
                .statut(StatutCampagne.EN_COURS)
                .build();
        Don don = Don.builder().donneurId(404L).groupeSanguin(GroupeSanguin.O_POSITIF).build();

        when(campagneService.findById(1L)).thenReturn(campagne);
        doThrow(new BusinessException("Le donneur 404 n'existe pas dans user-service"))
                .when(userValidationService).verifierDonneur(404L);

        assertThatThrownBy(() -> donService.enregistrerDon(1L, don))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("n'existe pas");
        verify(donRepository, never()).save(any(Don.class));
    }

    @Test
    void feignUserValidation_donneurActif_accepte() {
        FeignUserValidationService validator = new FeignUserValidationService(userClient);
        when(userClient.getUserById(7L))
                .thenReturn(new UserSummary(7L, "Malek", "K", "m@k.tn", "PATIENT", "ACTIVE"));

        assertThatCode(() -> validator.verifierDonneur(7L)).doesNotThrowAnyException();
    }

    @Test
    void feignUserValidation_donneurInexistant_lanceBusinessException() {
        FeignUserValidationService validator = new FeignUserValidationService(userClient);
        when(userClient.getUserById(7L))
                .thenThrow(new FeignException.NotFound("absent", requete("/api/users/7"), null, null));

        assertThatThrownBy(() -> validator.verifierDonneur(7L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("n'existe pas");
    }

    @Test
    void feignUserValidation_compteSuspendu_lanceBusinessException() {
        FeignUserValidationService validator = new FeignUserValidationService(userClient);
        when(userClient.getUserById(7L))
                .thenReturn(new UserSummary(7L, "Malek", "K", "m@k.tn", "PATIENT", "SUSPENDED"));

        assertThatThrownBy(() -> validator.verifierDonneur(7L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("SUSPENDED");
    }

    @Test
    void feignUserValidation_serviceIndisponible_lanceExternalServiceException() {
        FeignUserValidationService validator = new FeignUserValidationService(userClient);
        when(userClient.getUserById(7L))
                .thenThrow(new FeignException.ServiceUnavailable("down", requete("/api/users/7"), null, null));

        assertThatThrownBy(() -> validator.verifierDonneur(7L))
                .isInstanceOf(ExternalServiceException.class);
    }

    private static Request requete(String url) {
        return Request.create(Request.HttpMethod.GET, url, Map.of(), null, StandardCharsets.UTF_8,
                new RequestTemplate());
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
