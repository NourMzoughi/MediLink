package tn.esprit.medilink.medicalrecord.repository;

import tn.esprit.medilink.medicalrecord.entity.MedicalHistory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface MedicalHistoryRepository extends JpaRepository<MedicalHistory, Long>, JpaSpecificationExecutor<MedicalHistory> {

    @Query("select h.conditionName, count(h) from MedicalHistory h group by h.conditionName order by count(h) desc")
    List<Object[]> topConditions(Pageable pageable);

    @Query("select h from MedicalHistory h join fetch h.record "
            + "where lower(h.conditionName) like lower(concat('%', :condition, '%'))")
    List<MedicalHistory> findByConditionWithRecord(String condition);
}
