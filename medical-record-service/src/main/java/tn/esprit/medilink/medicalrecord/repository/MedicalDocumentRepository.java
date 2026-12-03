package tn.esprit.medilink.medicalrecord.repository;

import tn.esprit.medilink.medicalrecord.entity.MedicalDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface MedicalDocumentRepository extends JpaRepository<MedicalDocument, Long>, JpaSpecificationExecutor<MedicalDocument> {

    @Query("select d.documentType, count(d) from MedicalDocument d group by d.documentType")
    List<Object[]> countGroupByType();

    @Query("select d from MedicalDocument d join fetch d.record r where r.patientId = :patientId order by d.uploadedAt desc")
    List<MedicalDocument> findByPatientId(Long patientId);
}
