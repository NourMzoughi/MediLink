package com.medilink.forum.moderation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Système intelligent de modération des commentaires (AI-Powered Comment Moderation).
 * Trois avis sont combinés en un score de toxicité 0-100 :
 * <ol>
 *   <li><b>NLP + lexique</b> : normalisation (accents, leetspeak, lettres répétées ou séparées), recherche de termes
 *       insultants, vulgaires, agressifs, irrespectueux, harcelants ou discriminatoires, attaque personnelle, MAJUSCULES ;</li>
 *   <li><b>Machine Learning</b> : classifieur bayésien naïf entraîné au démarrage sur un jeu étiqueté
 *       (n-grammes de mots et de caractères), évalué par validation croisée à 5 plis ;</li>
 *   <li><b>IA générative</b> (facultative) : Gemini / Claude / Ollama pour le contexte.</li>
 * </ol>
 * Score ≥ seuil (50 par défaut, niveau Moyenne ou Élevée) : commentaire signalé (FLAGGED).
 */
@Service
public class ToxicityAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(ToxicityAnalyzer.class);

    private final LlmToxicityClassifier llm;
    private final int flagThreshold;
    private final NaiveBayesToxicityModel model;
    private final NaiveBayesToxicityModel.Metrics metrics;

    public ToxicityAnalyzer(LlmToxicityClassifier llm,
                            @Value("${forum.moderation.flag-threshold:50}") int flagThreshold,
                            @Value("${forum.moderation.dataset:moderation/toxicity-dataset.csv}") String dataset) {
        this.llm = llm;
        this.flagThreshold = flagThreshold;
        List<NaiveBayesToxicityModel.Sample> samples = loadDataset(dataset);
        long start = System.currentTimeMillis();
        this.model = NaiveBayesToxicityModel.train(samples);
        this.metrics = NaiveBayesToxicityModel.crossValidate(samples, 5, 0.5);
        log.info("Modèle de modération entraîné en {} ms : {} exemples, validation croisée {}",
                System.currentTimeMillis() - start, samples.size(), metrics);
    }

    static List<NaiveBayesToxicityModel.Sample> loadDataset(String path) {
        List<NaiveBayesToxicityModel.Sample> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new ClassPathResource(path).getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.strip();
                if (line.isEmpty() || line.startsWith("#") || line.length() < 3 || line.charAt(1) != ';') continue;
                out.add(new NaiveBayesToxicityModel.Sample(line.substring(2), line.charAt(0) == '1'));
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Jeu de données de modération introuvable : " + path, ex);
        }
        return out;
    }

    public int flagThreshold() { return flagThreshold; }
    public NaiveBayesToxicityModel.Metrics metrics() { return metrics; }
    public boolean llmAvailable() { return llm.available(); }

    public ToxicityAnalysis analyze(String text) {
        ToxicityLexicon.Result lex = ToxicityLexicon.analyze(text);
        int ml = (int) Math.round(model.probabilityToxic(text) * 100);
        var verdict = llm.classify(text);

        double score;
        if (verdict.isPresent()) {
            int g = verdict.get().score();
            score = 0.5 * g + 0.25 * ml + 0.25 * lex.score();
            if (g >= 80) score = Math.max(score, g);
            if (g <= 15 && lex.score() < 75) score = Math.min(score, 40);   // le contexte dit : pas d'attaque
        } else {
            score = 0.55 * lex.score() + 0.45 * ml;
            if (ml >= 80) score = Math.max(score, ml - 15);                  // modèle très confiant
        }
        if (lex.score() >= 75) score = Math.max(score, lex.score());        // insulte forte, menace, discrimination
        int finalScore = (int) Math.round(Math.max(0, Math.min(100, score)));
        ToxicityLevel level = ToxicityLevel.of(finalScore);

        Set<String> categories = new LinkedHashSet<>();
        lex.categories().forEach(c -> categories.add(c.label));
        verdict.ifPresent(v -> { if (v.score() >= 50) categories.addAll(v.categories()); });
        if (categories.isEmpty() && finalScore >= flagThreshold) categories.add("Propos inapproprié");
        List<String> terms = lex.matches().stream().map(ToxicityLexicon.Match::term).distinct().toList();

        StringBuilder why = new StringBuilder();
        if (!terms.isEmpty()) {
            why.append("Termes détectés : ").append(terms.stream().map(t -> "« " + t + " »").collect(Collectors.joining(", ")))
               .append(lex.directed() ? " (attaque directe d'une personne)" : "").append(". ");
        }
        if (lex.shouting()) why.append("Ton agressif (majuscules / !!!). ");
        why.append("Modèle ML : ").append(ml).append(" % de probabilité toxique.");
        verdict.ifPresent(v -> why.append(" IA ").append(v.engine()).append(" : ").append(v.score()).append("/100")
                .append(v.explanation().isBlank() ? "." : " — " + v.explanation()));

        return new ToxicityAnalysis(finalScore, level, finalScore >= flagThreshold, new ArrayList<>(categories), terms,
                lex.score(), ml, verdict.map(LlmToxicityClassifier.LlmVerdict::score).orElse(null),
                verdict.map(v -> "nlp+ml+" + v.engine()).orElse("nlp+ml"), why.toString().trim());
    }
}
