package com.medilink.forum.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Titre (sujet) écrit par le médecin, ex. « Bien récupérer après un don de sang », + catégorie et type. */
public record AiDraftRequest(
        @NotBlank(message = "Écrivez d'abord le titre de la publication")
        @Size(max = 500, message = "500 caractères maximum")
        String keywords,
        Long categoryId,
        /** CONSEIL (défaut), PREVENTION ou FAQ. */
        String kind
) {
}
