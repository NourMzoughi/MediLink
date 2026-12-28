package com.medilink.forum.moderation;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Couche NLP : normalisation des déformations et détection lexicale sans faux positifs médicaux. */
class NlpAndLexiconTest {

    @Test
    void normalizationUndoesObfuscation() {
        assertThat(TextNormalizer.normalize("C0NN4RD !!!")).isEqualTo("connard");
        assertThat(TextNormalizer.normalize("c.o.n.n.a.r.d")).isEqualTo("connard");
        assertThat(TextNormalizer.normalize("connnnnard")).isEqualTo("connard");
        assertThat(TextNormalizer.normalize("Imbécile")).isEqualTo("imbecile");
        assertThat(TextNormalizer.normalize("J'ai 10 mg de fer")).isEqualTo("j ai 10 mg de fer");   // les nombres restent
    }

    @Test
    void featuresContainWordsBigramsAndCharacterNgrams() {
        var f = TextNormalizer.features("Espèce d'idiots");
        assertThat(f).contains("w:espec", "w:idiot", "b:espec_idiot", "c:^idi", "c:ots$");   // racines + n-grammes
    }

    @Test
    void detectsInsultsVulgarityThreatsAndDiscrimination() {
        var r = ToxicityLexicon.analyze("T'es un connard, ferme ta gueule !");
        assertThat(r.categories()).contains(ToxicityLexicon.Category.INSULTE, ToxicityLexicon.Category.VULGARITE);
        assertThat(r.directed()).isTrue();
        assertThat(r.score()).isGreaterThanOrEqualTo(90);

        assertThat(ToxicityLexicon.analyze("Je vais te tuer").categories()).contains(ToxicityLexicon.Category.AGRESSIVITE);
        assertThat(ToxicityLexicon.analyze("sale arabe").categories()).contains(ToxicityLexicon.Category.DISCRIMINATION);
        assertThat(ToxicityLexicon.analyze("ya 7mar").score()).isGreaterThan(50);       // darija : 7mar = âne
        assertThat(ToxicityLexicon.analyze("يا حمار").score()).isGreaterThan(50);       // arabe
    }

    @Test
    void wholeWordsOnlyNoMedicalFalsePositives() {
        assertThat(ToxicityLexicon.analyze("Ma consultation chez le cardiologue s'est bien passée").score()).isZero();
        assertThat(ToxicityLexicon.analyze("Les résultats de mon analyse de sang sont normaux").score()).isZero();
        assertThat(ToxicityLexicon.analyze("Je suis crevé après mon don").score()).isZero();
        assertThat(ToxicityLexicon.analyze("Tu vas voir ton médecin demain ?").score()).isZero();
    }
}
