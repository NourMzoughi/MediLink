package tn.esprit.medilink.medicalrecord.config;

import tn.esprit.medilink.medicalrecord.entity.*;
import tn.esprit.medilink.medicalrecord.repository.MedicalRecordRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Inserts FICTITIOUS demo data when the database is empty (app.seed.enabled=true). */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
public class DataSeeder implements CommandLineRunner {

    private final MedicalRecordRepository recordRepository;

    @Override
    @Transactional
    public void run(String... args) {
        if (recordRepository.count() > 0) return;

        record(1L, RecordStatus.ACTIVE,
                new String[][]{{"Type 2 diabetes", "Controlled with metformin", "2021-03-14"},
                        {"Hypertension", "Mild, monitored monthly", "2022-07-02"}},
                new Object[][]{{DocumentType.LAB_RESULT, "hba1c-2025.pdf"}, {DocumentType.PRESCRIPTION, "metformin-prescription.pdf"}},
                new Object[][]{{101L, 1L, "Glycemia stable. Continue current treatment, control in 3 months."},
                        {102L, 2L, "Blood pressure 13/8. Advise low-salt diet."}}, 6);

        record(2L, RecordStatus.ACTIVE,
                new String[][]{{"Asthma", "Seasonal, triggered by pollen", "2015-04-20"},
                        {"Seasonal allergy", "Rhinitis in spring", "2016-05-11"}},
                new Object[][]{{DocumentType.IMAGING, "chest-xray.png"}, {DocumentType.REPORT, "pneumology-report.pdf"}},
                new Object[][]{{101L, 3L, "Inhaler use explained. Peak flow normal."}}, 5);

        record(3L, RecordStatus.ARCHIVED,
                new String[][]{{"Appendectomy", "Surgery without complication", "2012-09-30"}},
                new Object[][]{{DocumentType.REPORT, "surgery-report.pdf"}},
                new Object[][]{{103L, null, "Post-operative follow-up OK, record archived."}}, 4);

        record(4L, RecordStatus.ACTIVE,
                new String[][]{{"Migraine", "Episodes twice a month", "2020-01-08"},
                        {"Anemia", "Iron deficiency", "2023-11-19"},
                        {"Hypertension", "Recently diagnosed", "2024-02-10"}},
                new Object[][]{{DocumentType.LAB_RESULT, "blood-count.pdf"}, {DocumentType.PRESCRIPTION, "iron-supplement.pdf"},
                        {DocumentType.CERTIFICATE, "sport-certificate.pdf"}},
                new Object[][]{{102L, 4L, "Ferritin low, iron supplement for 3 months."},
                        {104L, 5L, "Migraine diary recommended."}}, 3);

        record(5L, RecordStatus.CLOSED,
                new String[][]{{"Fractured wrist", "Left wrist, cast 6 weeks", "2019-06-03"}},
                new Object[][]{{DocumentType.IMAGING, "wrist-xray.jpg"}},
                new Object[][]{{104L, 6L, "Bone healed, record closed."}}, 2);

        record(6L, RecordStatus.ACTIVE,
                new String[][]{{"Type 2 diabetes", "Diet and exercise", "2023-05-22"},
                        {"High cholesterol", "Statin started", "2024-01-15"}},
                new Object[][]{{DocumentType.LAB_RESULT, "lipid-panel.pdf"}},
                new Object[][]{{101L, 7L, "LDL decreasing, keep statin."}}, 1);

        record(7L, RecordStatus.ACTIVE,
                new String[][]{{"Asthma", "Childhood asthma, rare episodes", "2010-10-10"}},
                new Object[][]{{DocumentType.OTHER, "vaccination-card.pdf"}},
                new Object[][]{{103L, 8L, "Flu vaccine administered."}}, 0);

        log.info("Fictitious medical records seeded");
    }

    private void record(Long patientId, RecordStatus status, String[][] histories, Object[][] documents,
                        Object[][] notes, int monthsAgo) {
        LocalDateTime created = LocalDateTime.now().minusMonths(monthsAgo);
        MedicalRecord r = MedicalRecord.builder().patientId(patientId).status(status).build();
        for (String[] h : histories) {
            r.getHistories().add(MedicalHistory.builder().record(r).conditionName(h[0]).description(h[1])
                    .diagnosedAt(LocalDate.parse(h[2])).build());
        }
        for (Object[] d : documents) {
            r.getDocuments().add(MedicalDocument.builder().record(r).documentType((DocumentType) d[0])
                    .fileName((String) d[1]).uploadedAt(created.plusDays(2)).build());
        }
        for (Object[] n : notes) {
            r.getNotes().add(MedicalNote.builder().record(r).doctorId((Long) n[0]).consultationId((Long) n[1])
                    .content((String) n[2]).createdAt(created.plusDays(1)).build());
        }
        r = recordRepository.save(r);
        // createdAt is set by @PrePersist; back-date it so the "records per month" chart has data
        r.setCreatedAt(created);
    }
}
