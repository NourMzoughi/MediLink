package tn.esprit.medilink.medicalrecord.dto;

import java.util.List;

public record ChatResponse(String reply, List<String> toolsUsed) {
}
