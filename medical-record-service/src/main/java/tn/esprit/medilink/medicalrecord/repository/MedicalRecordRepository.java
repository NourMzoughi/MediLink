package tn.esprit.medilink.medicalrecord.repository;

import tn.esprit.medilink.medicalrecord.entity.MedicalRecord;
import tn.esprit.medilink.medicalrecord.entity.RecordStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface MedicalRecordRepository extends JpaRepository<MedicalRecord, Long>, JpaSpecificationExecutor<MedicalRecord> {

    List<MedicalRecord> findByPatientIdOrderByCreatedAtDesc(Long patientId);

    Optional<MedicalRecord> findFirstByPatientIdAndStatusOrderByCreatedAtDesc(Long patientId, RecordStatus status);

    long countByStatus(RecordStatus status);

    @Query("select count(distinct r.patientId) from MedicalRecord r")
    long countDistinctPatients();

    @Query("select r.status, count(r) from MedicalRecord r group by r.status")
    List<Object[]> countGroupByStatus();

    @Query("select year(r.createdAt), month(r.createdAt), count(r) from MedicalRecord r "
            + "group by year(r.createdAt), month(r.createdAt) order by year(r.createdAt), month(r.createdAt)")
    List<Object[]> countGroupByMonth();
}
