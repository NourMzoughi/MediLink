package tn.esprit.donsang.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tn.esprit.donsang.entity.*;
import tn.esprit.donsang.repository.CampagneSanteRepository;
import tn.esprit.donsang.repository.DonRepository;

import java.time.LocalDate;
import java.util.List;

/** Données initiales de démonstration pour tester immédiatement via Swagger ou l'API Gateway. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "blood-donation", name = "seed-data", havingValue = "true", matchIfMissing = true)
public class DataInitializer implements CommandLineRunner {

    private final CampagneSanteRepository campagneRepository;
    private final DonRepository donRepository;

    @Override
    public void run(String... args) {
        if (campagneRepository.count() > 0) {
            return;
        }

        LocalDate today = LocalDate.now();

        CampagneSante c1 = campagneRepository.save(CampagneSante.builder()
                .titre("Collecte Nationale ESPRIT")
                .description("Campagne de don de sang organisée sur le campus.")
                .type(TypeCampagne.DON_DE_SANG)
                .lieu("Tunis - Campus El Ghazala")
                .dateDebut(today.minusDays(2))
                .dateFin(today.plusDays(10))
                .objectifDons(100)
                .statut(StatutCampagne.EN_COURS)
                .build());

        campagneRepository.save(CampagneSante.builder()
                .titre("Campagne Hôpital Charles Nicolle")
                .description("Collecte d'urgence pour les groupes O- et A+.")
                .type(TypeCampagne.DON_DE_SANG)
                .lieu("Tunis - Bab Saadoun")
                .dateDebut(today.plusDays(5))
                .dateFin(today.plusDays(15))
                .objectifDons(80)
                .statut(StatutCampagne.PLANIFIEE)
                .build());

        campagneRepository.save(CampagneSante.builder()
                .titre("Vaccination Grippe Saisonnière")
                .description("Campagne de prévention automne-hiver.")
                .type(TypeCampagne.VACCINATION)
                .lieu("Ariana - Centre Médical")
                .dateDebut(today.minusDays(1))
                .dateFin(today.plusDays(20))
                .objectifDons(0)
                .statut(StatutCampagne.EN_COURS)
                .build());

        donRepository.saveAll(List.of(
                Don.builder()
                        .donneurId(101L)
                        .groupeSanguin(GroupeSanguin.O_POSITIF)
                        .quantiteMl(450)
                        .dateDon(today.minusDays(1))
                        .statut(StatutDon.EFFECTUE)
                        .campagne(c1)
                        .build(),
                Don.builder()
                        .donneurId(102L)
                        .groupeSanguin(GroupeSanguin.A_NEGATIF)
                        .quantiteMl(450)
                        .dateDon(today.minusDays(70))
                        .statut(StatutDon.EFFECTUE)
                        .campagne(c1)
                        .build()
        ));
    }
}
