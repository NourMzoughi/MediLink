package tn.esprit.donsang.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tn.esprit.donsang.entity.*;
import tn.esprit.donsang.exception.BusinessException;
import tn.esprit.donsang.exception.ResourceNotFoundException;
import tn.esprit.donsang.repository.DonRepository;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class DonService {

    /** Délai minimum entre deux dons de sang total (règle médicale simplifiée). */
    public static final int DELAI_MIN_JOURS = 56;

    private final DonRepository donRepository;
    private final CampagneSanteService campagneService;
    private final MedicalRecordValidationService medicalRecordValidationService;
    private final UserValidationService userValidationService;

    public List<Don> findAll() { return donRepository.findAll(); }

    public Don findById(Long id) {
        return donRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Don " + id + " introuvable"));
    }

    public List<Don> findByDonneur(Long donneurId) {
        return donRepository.findByDonneurIdOrderByDateDonDesc(donneurId);
    }

    public List<Don> findByCampagne(Long campagneId) {
        campagneService.findById(campagneId); // 404 si la campagne n'existe pas
        return donRepository.findByCampagneId(campagneId);
    }

    /** Enregistre un don dans une campagne, après vérification des règles métier. */
    public Don enregistrerDon(Long campagneId, Don don) {
        CampagneSante campagne = campagneService.findById(campagneId);

        if (campagne.getType() != TypeCampagne.DON_DE_SANG) {
            throw new BusinessException("Cette campagne n'est pas une campagne de don de sang");
        }
        if (campagne.getStatut() == StatutCampagne.TERMINEE || campagne.getStatut() == StatutCampagne.ANNULEE) {
            throw new BusinessException("La campagne est " + campagne.getStatut());
        }
        // Appel synchrone Feign vers user-service : le donneur doit exister et être actif
        userValidationService.verifierDonneur(don.getDonneurId());
        if (!(Boolean) verifierEligibilite(don.getDonneurId()).get("eligible")) {
            throw new BusinessException("Le donneur n'est pas encore éligible (moins de "
                    + DELAI_MIN_JOURS + " jours depuis son dernier don)");
        }
        // S6 : appel synchrone Feign vers medical-record-service pour vérifier le groupe sanguin
        medicalRecordValidationService.verifierGroupeSanguin(don.getDonneurId(), don.getGroupeSanguin());

        don.setId(null);
        don.setCampagne(campagne);
        if (don.getDateDon() == null) don.setDateDon(LocalDate.now());
        if (don.getQuantiteMl() == null) don.setQuantiteMl(450);
        if (don.getStatut() == null) don.setStatut(StatutDon.EFFECTUE);
        return donRepository.save(don);
        // Plus tard (S7) : publier un événement "DonEffectue" via RabbitMQ
    }

    public Don changerStatut(Long id, StatutDon statut) {
        Don d = findById(id);
        d.setStatut(statut);
        return donRepository.save(d);
    }

    public void delete(Long id) { donRepository.delete(findById(id)); }

    /** Un donneur est éligible si son dernier don effectué date d'au moins 56 jours. */
    public Map<String, Object> verifierEligibilite(Long donneurId) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("donneurId", donneurId);
        Optional<Don> dernier = donRepository
                .findFirstByDonneurIdAndStatutOrderByDateDonDesc(donneurId, StatutDon.EFFECTUE);
        if (dernier.isEmpty()) {
            res.put("eligible", true);
            res.put("message", "Aucun don précédent");
            return res;
        }
        LocalDate dateDernier = dernier.get().getDateDon();
        long jours = ChronoUnit.DAYS.between(dateDernier, LocalDate.now());
        res.put("dernierDon", dateDernier);
        res.put("eligible", jours >= DELAI_MIN_JOURS);
        res.put("prochaineDatePossible", dateDernier.plusDays(DELAI_MIN_JOURS));
        return res;
    }

    /** Nombre de dons effectués par groupe sanguin (utile pour repérer les pénuries). */
    public Map<String, Long> statistiquesParGroupe() {
        Map<String, Long> stats = new LinkedHashMap<>();
        for (GroupeSanguin g : GroupeSanguin.values()) stats.put(g.name(), 0L);
        for (Object[] row : donRepository.compterDonsParGroupe()) {
            stats.put(((GroupeSanguin) row[0]).name(), (Long) row[1]);
        }
        return stats;
    }
}
