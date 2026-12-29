package com.medilink.forum.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PostCreateRequest(
        @Schema(example = "1")
        @NotNull(message = "La catégorie est obligatoire")
        Long categoryId,

        @Schema(example = "10", description = "Identifiant de l'utilisateur (microservice Utilisateur)")
        @NotNull(message = "L'auteur est obligatoire")
        @Positive(message = "authorId doit être positif")
        Long authorId,

        @Schema(example = "Combien de verres d'eau par jour ?")
        @NotBlank(message = "Le titre est obligatoire")
        @Size(min = 5, max = 200, message = "Le titre doit contenir entre 5 et 200 caractères")
        String title,

        @Schema(example = "Je me demande quelle quantité d'eau il faut boire chaque jour pour rester en bonne santé.")
        @NotBlank(message = "Le contenu est obligatoire")
        @Size(min = 10, max = 10000, message = "Le contenu doit contenir entre 10 et 10000 caractères")
        String content
) {
}
