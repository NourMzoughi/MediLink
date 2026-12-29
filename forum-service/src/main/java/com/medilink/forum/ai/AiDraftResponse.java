package com.medilink.forum.ai;

/** Brouillon proposé (l'utilisateur le relit avant de publier). source : "claude" ou "modele-local". */
public record AiDraftResponse(String title, String content, String source, String model) {
}
