package com.medilink.forum.moderation;

/** Niveau de toxicité attribué à un commentaire à partir de son score (0 à 100). */
public enum ToxicityLevel {
    AUCUNE("Aucune"), FAIBLE("Faible"), MOYENNE("Moyenne"), ELEVEE("Élevée");

    public final String label;

    ToxicityLevel(String label) { this.label = label; }

    public static ToxicityLevel of(int score) {
        if (score >= 75) return ELEVEE;
        if (score >= 50) return MOYENNE;
        if (score >= 25) return FAIBLE;
        return AUCUNE;
    }
}
