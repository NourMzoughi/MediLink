package com.medilink.forum.dto;

import java.util.Map;

/** Tableau de bord de la modération IA : volumes, niveaux, catégories et qualité du modèle ML. */
public record ModerationStatsResponse(
        long totalComments,
        long flagged,
        long approved,
        long visible,
        Map<String, Long> byLevel,
        Map<String, Long> byCategory,
        int flagThreshold,
        boolean llmAvailable,
        Map<String, Object> model
) {
}
