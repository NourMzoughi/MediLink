package com.medilink.forum.moderation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/** Combinaison NLP + modèle ML (+ IA générative simulée) et qualité du modèle par validation croisée. */
class ToxicityAnalyzerTest {

    static ToxicityAnalyzer analyzer;

    static LlmToxicityClassifier llm(boolean enabled, String apiUrl, String apiKey) {
        return new LlmToxicityClassifier(new ObjectMapper(), enabled, "", "claude-haiku-5-5", "http://localhost:1",
                apiUrl, apiKey, "gemini-flash-latest", "", "qwen2.5:1.5b", 5);
    }

    @BeforeAll
    static void train() {
        analyzer = new ToxicityAnalyzer(llm(false, "", ""), 50, "moderation/toxicity-dataset.csv");
    }

    @Test
    void modelIsTrainedAndEvaluatedByCrossValidation() {
        var m = analyzer.metrics();
        assertThat(m.samples()).isGreaterThan(200);
        assertThat(m.folds()).isEqualTo(5);
        assertThat(m.accuracy()).isGreaterThan(0.8);
        assertThat(m.f1()).isGreaterThan(0.8);
    }

    @Test
    void respectfulCommentsStayVisible() {
        for (String ok : new String[] {"Merci docteur pour ces conseils très clairs.", "Je ne suis pas d'accord avec vous docteur",
                "J'ai un parasite intestinal, est-ce grave ?", "Je suis crevé après mon don", "Merci mais j'ai déjà essayé, ça ne marche pas"}) {
            ToxicityAnalysis a = analyzer.analyze(ok);
            assertThat(a.flagged()).as(ok).isFalse();
            assertThat(a.level()).as(ok).isIn(ToxicityLevel.AUCUNE, ToxicityLevel.FAIBLE);
        }
    }

    @Test
    void insultingCommentIsFlaggedWithHighToxicity() {
        ToxicityAnalysis a = analyzer.analyze("T'es un connard, ferme ta gueule");
        assertThat(a.flagged()).isTrue();
        assertThat(a.level()).isEqualTo(ToxicityLevel.ELEVEE);
        assertThat(a.score()).isGreaterThanOrEqualTo(75);
        assertThat(a.categories()).contains("Insulte", "Vulgarité");
        assertThat(a.terms()).contains("connard", "ferme ta gueule");
        assertThat(a.engine()).isEqualTo("nlp+ml");
        assertThat(a.explanation()).contains("connard", "Modèle ML");
    }

    @Test
    void obfuscatedAndUnknownInsultsAreCaughtByNlpAndMachineLearning() {
        assertThat(analyzer.analyze("c0nn4rd").flagged()).isTrue();          // NLP : leetspeak
        assertThat(analyzer.analyze("C O N N A R D").flagged()).isTrue();    // NLP : lettres séparées
        ToxicityAnalysis ml = analyzer.analyze("Espèce de cafard répugnant"); // absent du lexique : modèle ML
        assertThat(ml.lexiconScore()).isZero();
        assertThat(ml.mlScore()).isGreaterThanOrEqualTo(80);
        assertThat(ml.flagged()).isTrue();
    }

    @Test
    void generativeAiAddsContextWhenConfigured() throws Exception {
        HttpServer fake = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        fake.createContext("/v1beta/openai/chat/completions", ex -> {
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            int score = body.contains("voleurs") ? 85 : 5;
            String inner = "{\\\"score\\\":" + score + ",\\\"categories\\\":[\\\"Irrespect / mépris\\\"],\\\"explanation\\\":\\\"Accusation insultante.\\\"}";
            byte[] out = ("{\"choices\":[{\"message\":{\"content\":\"" + inner + "\"}}]}").getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        fake.start();
        try {
            var withAi = new ToxicityAnalyzer(llm(true, "http://127.0.0.1:" + fake.getAddress().getPort() + "/v1beta/openai", "AQ.test"),
                    50, "moderation/toxicity-dataset.csv");
            ToxicityAnalysis a = withAi.analyze("Vous êtes des voleurs");
            assertThat(a.llmScore()).isEqualTo(85);
            assertThat(a.flagged()).isTrue();
            assertThat(a.engine()).startsWith("nlp+ml+");   // nom du fournisseur selon l URL (gemini en vrai)
            assertThat(a.categories()).contains("Irrespect / mépris");
            // contexte médical jugé sans danger par l'IA : pas de signalement
            assertThat(withAi.analyze("J'ai du mal à chier depuis trois jours, que faire ?").flagged()).isFalse();
        } finally {
            fake.stop(0);
        }
    }
}
