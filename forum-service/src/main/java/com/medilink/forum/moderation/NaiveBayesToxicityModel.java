package com.medilink.forum.moderation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Modèle de Machine Learning : classifieur bayésien naïf multinomial « binarisé » (chaque caractéristique compte
 * une fois par texte), lissage de Laplace. Entraîné sur un jeu de commentaires étiquetés (toxique / correct),
 * à partir des caractéristiques NLP de {@link TextNormalizer#features(String)}.
 * La probabilité est calibrée par la moyenne du log-rapport par caractéristique, pour ne pas saturer à 0 ou 1
 * sur les textes longs.
 */
public final class NaiveBayesToxicityModel {

    /** Exemple étiqueté du jeu d'entraînement. */
    public record Sample(String text, boolean toxic) { }

    /** Qualité mesurée par validation croisée. */
    public record Metrics(int samples, int toxicSamples, int folds, double accuracy, double precision,
                          double recall, double f1, int vocabulary) { }

    private static final double ALPHA = 1.0;
    private static final double CALIBRATION = 4.0;

    private final Map<String, Integer>[] counts;
    private final int[] totals = new int[2];
    private final int[] docs = new int[2];
    private final Set<String> vocabulary = new HashSet<>();

    @SuppressWarnings("unchecked")
    private NaiveBayesToxicityModel() {
        counts = new Map[] { new HashMap<String, Integer>(), new HashMap<String, Integer>() };
    }

    public static NaiveBayesToxicityModel train(List<Sample> samples) {
        NaiveBayesToxicityModel m = new NaiveBayesToxicityModel();
        for (Sample s : samples) {
            int c = s.toxic() ? 1 : 0;
            m.docs[c]++;
            for (String f : new LinkedHashSet<>(TextNormalizer.features(s.text()))) {
                m.counts[c].merge(f, 1, Integer::sum);
                m.totals[c]++;
                m.vocabulary.add(f);
            }
        }
        return m;
    }

    /** Probabilité (0 à 1) que le texte soit toxique. */
    public double probabilityToxic(String text) {
        Set<String> features = new LinkedHashSet<>(TextNormalizer.features(text));
        double v = vocabulary.size();
        double sum = 0;
        int known = 0;
        for (String f : features) {
            if (!vocabulary.contains(f)) continue;
            double pT = (counts[1].getOrDefault(f, 0) + ALPHA) / (totals[1] + ALPHA * v);
            double pO = (counts[0].getOrDefault(f, 0) + ALPHA) / (totals[0] + ALPHA * v);
            sum += Math.log(pT) - Math.log(pO);
            known++;
        }
        if (known == 0) {
            return 0.0;   // texte sans aucun indice connu : pas de raison de le croire toxique
        }
        double prior = Math.log((docs[1] + 1.0) / (docs[0] + 1.0));
        double avg = sum / known;
        // confiance réduite quand peu de caractéristiques connues (textes très courts)
        double weight = Math.min(1.0, known / 12.0);
        return 1.0 / (1.0 + Math.exp(-(CALIBRATION * avg * weight + prior * 0.2)));
    }

    public int vocabularySize() { return vocabulary.size(); }

    /** Validation croisée stratifiée à k plis (graine fixe : résultats reproductibles). */
    public static Metrics crossValidate(List<Sample> samples, int folds, double threshold) {
        List<Sample> toxic = new ArrayList<>(), ok = new ArrayList<>();
        samples.forEach(s -> (s.toxic() ? toxic : ok).add(s));
        Collections.shuffle(toxic, new Random(42));
        Collections.shuffle(ok, new Random(43));
        int tp = 0, fp = 0, tn = 0, fn = 0;
        for (int k = 0; k < folds; k++) {
            List<Sample> train = new ArrayList<>(), test = new ArrayList<>();
            for (int i = 0; i < toxic.size(); i++) (i % folds == k ? test : train).add(toxic.get(i));
            for (int i = 0; i < ok.size(); i++) (i % folds == k ? test : train).add(ok.get(i));
            NaiveBayesToxicityModel m = train(train);
            for (Sample s : test) {
                boolean predicted = m.probabilityToxic(s.text()) >= threshold;
                if (predicted && s.toxic()) tp++;
                else if (predicted) fp++;
                else if (s.toxic()) fn++;
                else tn++;
            }
        }
        double accuracy = (tp + tn) / (double) Math.max(1, tp + tn + fp + fn);
        double precision = tp / (double) Math.max(1, tp + fp);
        double recall = tp / (double) Math.max(1, tp + fn);
        double f1 = precision + recall == 0 ? 0 : 2 * precision * recall / (precision + recall);
        return new Metrics(samples.size(), toxic.size(), folds, round(accuracy), round(precision), round(recall),
                round(f1), train(samples).vocabularySize());
    }

    private static double round(double d) {
        return Math.round(d * 1000) / 1000.0;
    }
}
