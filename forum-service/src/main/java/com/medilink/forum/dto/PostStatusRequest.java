package com.medilink.forum.dto;

import com.medilink.forum.entity.PostStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PostStatusRequest(
        @Schema(example = "HIDDEN")
        @NotNull(message = "Le statut est obligatoire")
        PostStatus status,

        @Schema(example = "Contenu médical trompeur")
        @Size(max = 500)
        String reason
) {
}
