package tn.esprit.medilink.medicalrecord.dto;

import tn.esprit.medilink.medicalrecord.entity.DocumentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Metadata only. Files are sent as multipart to the /upload endpoint. */
public record MedicalDocumentRequest(
        @NotNull(message = "documentType is required") DocumentType documentType,
        @NotBlank(message = "fileName is required") @Size(max = 255) String fileName) {
}
