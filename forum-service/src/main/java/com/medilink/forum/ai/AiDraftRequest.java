package com.medilink.forum.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Mots-clés saisis par l'utilisateur (ex. « fatigue après don de sang ») + catégorie choisie. */
public record AiDraftRequest(
        @NotBlank(message = "Écrivez au moins un mot-clé")
        @Size(max = 500, message = "500 caractères maximum")
        String keywords,
        Long categoryId,
        /** QUESTION (défaut), CONSEIL ou TEMOIGNAGE. */
        String kind
) {
}
