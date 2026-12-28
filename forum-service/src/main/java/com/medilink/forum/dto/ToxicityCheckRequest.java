package com.medilink.forum.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Texte à tester avec le détecteur (outil de l'administrateur). */
public record ToxicityCheckRequest(@NotBlank @Size(max = 2000) String text) {
}
