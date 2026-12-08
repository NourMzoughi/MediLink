package com.medilink.forum.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommentUpdateRequest(
        @NotBlank(message = "Le contenu est obligatoire")
        @Size(min = 2, max = 5000, message = "Le commentaire doit contenir entre 2 et 5000 caractères")
        String content
) {
}
