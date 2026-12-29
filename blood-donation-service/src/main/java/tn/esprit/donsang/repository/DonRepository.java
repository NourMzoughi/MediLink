package tn.esprit.donsang.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import tn.esprit.donsang.entity.Don;
import tn.esprit.donsang.entity.GroupeSanguin;
import tn.esprit.donsang.entity.StatutDon;

import java.util.List;
import java.util.Optional;

public interface DonRepository extends JpaRepository<Don, Long> {
    List<Don> findByDonneurIdOrderByDateDonDesc(Long donneurId);
    List<Don> findByCampagneId(Long campagneId);
    long countByCampagneIdAndStatut(Long campagneId, StatutDon statut);
    Optional<Don> findFirstByDonneurIdAndStatutOrderByDateDonDesc(Long donneurId, StatutDon statut);

    @Query("select d.groupeSanguin, count(d) from Don d where d.statut = 'EFFECTUE' group by d.groupeSanguin")
    List<Object[]> compterDonsParGroupe();

    long countByGroupeSanguinAndStatut(GroupeSanguin groupe, StatutDon statut);
}
