package com.medilink.eventvolunteer.exception;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

@Schema(description = "Structure commune des erreurs de l’API")
public record ApiError(
        Instant timestamp,
        @Schema(example = "400") int status,
        @Schema(example = "VALIDATION_FAILED") String code,
        String message,
        String path,
        List<Violation> violations) {

    public record Violation(String field, String message) {}
}
