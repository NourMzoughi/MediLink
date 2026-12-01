package tn.esprit.donsang.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor @Builder
public class CampagneSante {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Le titre est obligatoire")
    private String titre;

    @Column(unique = true)
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private Long sourceEventId;

    @Column(length = 1000)
    @Size(max = 1000)
    private String description;

    @NotNull(message = "Le type est obligatoire")
    @Enumerated(EnumType.STRING)
    private TypeCampagne type;

    @NotBlank(message = "Le lieu est obligatoire")
    private String lieu;

    @NotNull
    private LocalDate dateDebut;

    @NotNull
    private LocalDate dateFin;

    /** Nombre de dons visés (pour une campagne de don de sang). */
    @PositiveOrZero
    private Integer objectifDons;

    @Enumerated(EnumType.STRING)
    private StatutCampagne statut;

    @JsonIgnore
    @OneToMany(mappedBy = "campagne", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Don> dons = new ArrayList<>();
}
