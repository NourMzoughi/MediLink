package com.medilink.forum.dto;

import com.medilink.forum.entity.ReportStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record ReportDecisionRequest(
        @Schema(example = "ACCEPTED", description = "ACCEPTED ou REJECTED")
        @NotNull(message = "La décision est obligatoire")
        ReportStatus status
) {
}
