package com.medilink.forum.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ReportCreateRequest(
        @Schema(example = "12")
        @NotNull(message = "reporterId est obligatoire")
        @Positive(message = "reporterId doit être positif")
        Long reporterId,

        @Schema(example = "Conseil médical dangereux")
        @NotBlank(message = "Le motif est obligatoire")
        @Size(min = 5, max = 500, message = "Le motif doit contenir entre 5 et 500 caractères")
        String reason
) {
}
