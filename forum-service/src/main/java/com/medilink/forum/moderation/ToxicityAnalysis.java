package com.medilink.forum.moderation;

import java.util.List;

/**
 * Résultat de l'analyse d'un commentaire.
 * @param score        score final 0 à 100 (combinaison lexique NLP + modèle ML + IA générative si configurée)
 * @param level        niveau de toxicité
 * @param flagged      true si le commentaire est jugé inapproprié (score ≥ seuil) : il passe en FLAGGED
 * @param categories   catégories détectées (Insulte, Vulgarité, Agressivité…)
 * @param terms        termes offensants trouvés par le lexique
 * @param lexiconScore score du lexique (0-100)
 * @param mlScore      probabilité de toxicité du modèle bayésien, en % (0-100)
 * @param llmScore     score de l'IA générative (Gemini/Claude/Ollama) ou null si non utilisée
 * @param engine       moteurs utilisés, ex. « nlp+ml » ou « nlp+ml+gemini »
 * @param explanation  explication lisible pour l'administrateur
 */
public record ToxicityAnalysis(int score, ToxicityLevel level, boolean flagged, List<String> categories,
                               List<String> terms, int lexiconScore, int mlScore, Integer llmScore,
                               String engine, String explanation) {
}
