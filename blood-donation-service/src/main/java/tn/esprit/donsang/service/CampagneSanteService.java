package tn.esprit.donsang.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tn.esprit.donsang.entity.*;
import tn.esprit.donsang.exception.BusinessException;
import tn.esprit.donsang.exception.ResourceNotFoundException;
import tn.esprit.donsang.repository.CampagneSanteRepository;
import tn.esprit.donsang.repository.DonRepository;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CampagneSanteService {

    private final CampagneSanteRepository campagneRepository;
    private final DonRepository donRepository;

    public List<CampagneSante> findAll() { return campagneRepository.findAll(); }

    public CampagneSante findById(Long id) {
        return campagneRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne " + id + " introuvable"));
    }

    public List<CampagneSante> findByType(TypeCampagne type) { return campagneRepository.findByType(type); }

    /** Campagnes dont la période inclut aujourd'hui. */
    public List<CampagneSante> findActives() {
        LocalDate today = LocalDate.now();
        return campagneRepository.findByDateDebutLessThanEqualAndDateFinGreaterThanEqual(today, today);
    }

    public CampagneSante create(CampagneSante c) {
        verifierDates(c);
        c.setId(null);
        if (c.getStatut() == null) c.setStatut(StatutCampagne.PLANIFIEE);
        return campagneRepository.save(c);
        // Plus tard (S7) : publier un événement "CampagneCreee" via RabbitMQ
    }

    public CampagneSante update(Long id, CampagneSante c) {
        CampagneSante existante = findById(id);
        verifierDates(c);
        existante.setTitre(c.getTitre());
        existante.setDescription(c.getDescription());
        existante.setType(c.getType());
        existante.setLieu(c.getLieu());
        existante.setDateDebut(c.getDateDebut());
        existante.setDateFin(c.getDateFin());
        existante.setObjectifDons(c.getObjectifDons());
        if (c.getStatut() != null) existante.setStatut(c.getStatut());
        return campagneRepository.save(existante);
    }

    public CampagneSante changerStatut(Long id, StatutCampagne statut) {
        CampagneSante c = findById(id);
        c.setStatut(statut);
        return campagneRepository.save(c);
    }

    public void delete(Long id) { campagneRepository.delete(findById(id)); }

    /** Progression d'une campagne : dons effectués / objectif. */
    public Map<String, Object> progression(Long id) {
        CampagneSante c = findById(id);
        long effectues = donRepository.countByCampagneIdAndStatut(id, StatutDon.EFFECTUE);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("campagneId", id);
        res.put("titre", c.getTitre());
        res.put("objectifDons", c.getObjectifDons());
        res.put("donsEffectues", effectues);
        if (c.getObjectifDons() != null && c.getObjectifDons() > 0) {
            res.put("pourcentage", Math.round(effectues * 100.0 / c.getObjectifDons()));
        }
        return res;
    }

    private void verifierDates(CampagneSante c) {
        if (c.getDateDebut() != null && c.getDateFin() != null && c.getDateFin().isBefore(c.getDateDebut())) {
            throw new BusinessException("La date de fin doit être après la date de début");
        }
    }
}
