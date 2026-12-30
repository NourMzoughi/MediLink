package com.medilink.forum.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CommentCreateRequest(
        @Schema(example = "11")
        @NotNull(message = "L'auteur est obligatoire")
        @Positive(message = "authorId doit être positif")
        Long authorId,

        @Schema(example = "En général on conseille environ 1,5 à 2 litres par jour.")
        @NotBlank(message = "Le contenu est obligatoire")
        @Size(min = 2, max = 5000, message = "Le commentaire doit contenir entre 2 et 5000 caractères")
        String content
) {
}
