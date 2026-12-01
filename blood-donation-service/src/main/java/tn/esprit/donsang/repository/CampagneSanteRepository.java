package tn.esprit.donsang.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.donsang.entity.CampagneSante;
import tn.esprit.donsang.entity.StatutCampagne;
import tn.esprit.donsang.entity.TypeCampagne;

import java.time.LocalDate;
import java.util.List;

public interface CampagneSanteRepository extends JpaRepository<CampagneSante, Long> {
    boolean existsBySourceEventId(Long sourceEventId);

    List<CampagneSante> findByType(TypeCampagne type);
    List<CampagneSante> findByStatut(StatutCampagne statut);
    List<CampagneSante> findByDateDebutLessThanEqualAndDateFinGreaterThanEqual(LocalDate d1, LocalDate d2);
}
