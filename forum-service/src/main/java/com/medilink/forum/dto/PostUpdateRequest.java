package com.medilink.forum.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** categoryId est facultatif : null = on garde la catégorie actuelle. */
public record PostUpdateRequest(
        Long categoryId,

        @NotBlank(message = "Le titre est obligatoire")
        @Size(min = 5, max = 200, message = "Le titre doit contenir entre 5 et 200 caractères")
        String title,

        @NotBlank(message = "Le contenu est obligatoire")
        @Size(min = 10, max = 10000, message = "Le contenu doit contenir entre 10 et 10000 caractères")
        String content
) {
}
