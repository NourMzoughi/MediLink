package tn.esprit.donsang.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;

import java.time.LocalDate;

@Entity
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor @Builder
public class Don {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Id de l'utilisateur (géré par un autre microservice : on stocke seulement l'id). */
    @NotNull(message = "L'id du donneur est obligatoire")
    private Long donneurId;

    @NotNull(message = "Le groupe sanguin est obligatoire")
    @Enumerated(EnumType.STRING)
    private GroupeSanguin groupeSanguin;

    /** Volume en millilitres (un don standard fait environ 450 ml). */
    @Min(100) @Max(650)
    private Integer quantiteMl;

    private LocalDate dateDon;

    @Enumerated(EnumType.STRING)
    private StatutDon statut;

    @ManyToOne
    @JoinColumn(name = "campagne_id")
    private CampagneSante campagne;
}
