package com.medilink.forum.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategoryRequest(
        @Schema(example = "Nutrition")
        @NotBlank(message = "Le nom est obligatoire")
        @Size(min = 2, max = 100, message = "Le nom doit contenir entre 2 et 100 caractères")
        String name,

        @Schema(example = "Questions sur l'alimentation et les régimes")
        @Size(max = 500, message = "La description ne doit pas dépasser 500 caractères")
        String description
) {
}
