package tn.esprit.medilink.medicalrecord.repository;

import tn.esprit.medilink.medicalrecord.entity.MedicalNote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface MedicalNoteRepository extends JpaRepository<MedicalNote, Long>, JpaSpecificationExecutor<MedicalNote> {

    @Query("select n.doctorId, count(n) from MedicalNote n group by n.doctorId order by count(n) desc")
    List<Object[]> countGroupByDoctor();

    @Query("select n from MedicalNote n join fetch n.record where n.doctorId = :doctorId order by n.createdAt desc")
    List<MedicalNote> findByDoctorIdWithRecord(Long doctorId);

    boolean existsByConsultationId(Long consultationId);
}
