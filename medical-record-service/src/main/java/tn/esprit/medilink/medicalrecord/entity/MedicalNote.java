package tn.esprit.medilink.medicalrecord.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** consultationId references appointment-service, doctorId references user-service. */
@Entity
@Table(name = "medical_notes")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MedicalNote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "record_id")
    private MedicalRecord record;

    private Long consultationId;

    @Column(nullable = false)
    private Long doctorId;

    @Column(nullable = false, length = 4000)
    private String content;

    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
