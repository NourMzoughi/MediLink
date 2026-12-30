package tn.esprit.donsang.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tn.esprit.donsang.entity.GroupeSanguin;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Vue minimale d'un dossier médical renvoyée par medical-record-service (S6, OpenFeign).
 * Accepte plusieurs noms/formats possibles pour le groupe sanguin (ex. "O_POSITIF" ou "O+").
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MedicalRecordSummary(
        Long id,
        Long patientId,
        String groupeSanguin,
        String bloodGroup,
        String bloodType
) {
    private static final Map<String, GroupeSanguin> SYMBOL_MAP = Map.of(
            "A+", GroupeSanguin.A_POSITIF,
            "A-", GroupeSanguin.A_NEGATIF,
            "B+", GroupeSanguin.B_POSITIF,
            "B-", GroupeSanguin.B_NEGATIF,
            "AB+", GroupeSanguin.AB_POSITIF,
            "AB-", GroupeSanguin.AB_NEGATIF,
            "O+", GroupeSanguin.O_POSITIF,
            "O-", GroupeSanguin.O_NEGATIF
    );

    public Optional<GroupeSanguin> resolveGroupeSanguin() {
        String raw = firstNonBlank(groupeSanguin, bloodGroup, bloodType);
        if (raw == null) {
            return Optional.empty();
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (SYMBOL_MAP.containsKey(normalized)) {
            return Optional.of(SYMBOL_MAP.get(normalized));
        }
        try {
            return Optional.of(GroupeSanguin.valueOf(normalized));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return null;
    }
}
