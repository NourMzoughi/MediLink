package tn.esprit.medilink.medicalrecord.dto;

import tn.esprit.medilink.medicalrecord.entity.RecordStatus;
import jakarta.validation.constraints.NotNull;

public record StatusUpdateRequest(@NotNull RecordStatus status) {
}
