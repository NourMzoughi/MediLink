package com.medilink.forum.moderation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lexique de propos offensants (français, darija en lettres latines, arabe, anglais), chaque terme avec sa
 * catégorie et sa gravité. Les termes sont comparés au texte NORMALISÉ (voir {@link TextNormalizer}) :
 * mot entier (pas « con » dans « consultation »), expressions de plusieurs mots, et préfixes (« encul* »).
 */
public final class ToxicityLexicon {

    public enum Category {
        INSULTE("Insulte"), VULGARITE("Vulgarité"), AGRESSIVITE("Agressivité / menace"),
        IRRESPECT("Irrespect / mépris"), HARCELEMENT("Harcèlement"), DISCRIMINATION("Propos discriminatoire");

        public final String label;
        Category(String label) { this.label = label; }
    }

    /** Gravité 1 (léger) à 4 (très grave) → points de toxicité. */
    static int points(int severity) {
        return switch (severity) { case 1 -> 30; case 2 -> 55; case 3 -> 75; default -> 90; };
    }

    record Term(String text, Category category, int severity, boolean prefix) { }

    /** Terme trouvé dans le commentaire. */
    public record Match(String term, Category category, int severity) { }

    /** Résultat de l'analyse lexicale. */
    public record Result(int score, List<Match> matches, boolean directed, boolean shouting) {
        public Set<Category> categories() {
            Set<Category> c = new LinkedHashSet<>();
            matches.forEach(m -> c.add(m.category()));
            return c;
        }
    }

    private static final List<Term> TERMS = new ArrayList<>();

    private static void add(Category c, int severity, String... terms) {
        for (String t : terms) {
            boolean prefix = t.endsWith("*");
            TERMS.add(new Term(prefix ? t.substring(0, t.length() - 1) : t, c, severity, prefix));
        }
    }

    static {
        // --- insultes ---
        add(Category.INSULTE, 1, "nul", "nulle", "nuls", "guignol", "clown", "loser", "looser", "menteur", "menteuse",
                "ignorant", "ignorante", "incompetent", "incompetente", "bete", "andouille", "nigaud", "boulet");
        add(Category.INSULTE, 2, "idiot", "idiote", "idiots", "imbecile", "imbeciles", "cretin", "cretine", "debile",
                "debiles", "abruti", "abrutie", "stupide", "stupides", "minable", "minables", "bouffon", "bouffonne",
                "naze", "tocard", "tocarde", "charlatan", "charlatans", "escroc", "escrocs", "pauvre type", "pauvre fille",
                "cervelle de moineau", "tete de mule", "moron", "stupid", "dumb", "hmar", "tmar", "bhim", "kalb", "klb",
                "msatek", "mestek", "غبي", "حمار", "كلب", "حيوان");
        add(Category.INSULTE, 3, "con", "conne", "cons", "connard", "connards", "connasse", "salaud", "salauds",
                "salopard", "ordure", "ordures", "raclure", "enfoire", "enfoiree", "batard", "batards", "pourriture",
                "crevure", "merdeux", "sous merde", "gogol", "attarde", "attardee", "asshole", "bastard", "bitch",
                "حقير", "كلب ابن كلب");
        // --- vulgarité ---
        add(Category.VULGARITE, 1, "bordel", "chiant", "chiante", "emmerdant");
        add(Category.VULGARITE, 2, "merde", "merdique", "putain", "ptn", "chier", "foutre", "cul", "couille*",
                "gueule", "tg", "shit", "khra", "تفو", "لعنة");
        add(Category.VULGARITE, 3, "ta gueule", "ferme ta gueule", "bite", "pute", "putes", "salope", "salopes",
                "encul*", "nique", "niquer", "nik", "nikomok", "ntm", "fdp", "fils de pute", "va te faire foutre",
                "va te faire", "fuck*", "zebi", "zab", "zok", "nayek", "9ahba", "9atba", "qahba", "kahba",
                "زبي", "نيك", "قحبة", "كس", "يلعن");
        // --- agressivité / menaces ---
        add(Category.AGRESSIVITE, 2, "degage", "casse toi", "ferme la", "la ferme", "tais toi", "je te deteste",
                "shut up", "skot");
        add(Category.AGRESSIVITE, 3, "tu vas le regretter", "fais gaffe a toi", "tu vas payer", "je vais m occuper de toi");
        add(Category.AGRESSIVITE, 4, "je vais te tuer", "je vais te frapper", "je vais te casser", "va crever",
                "va mourir", "je te tue", "on va te tuer", "nqatlek", "نقتلك");
        // --- irrespect / mépris ---
        add(Category.IRRESPECT, 1, "ridicule", "lamentable", "n importe quoi", "inutile");
        add(Category.IRRESPECT, 2, "pathetique", "honte a toi", "va te soigner", "retourne a l ecole",
                "personne ne t a demande", "tu sers a rien", "sers a rien", "t es qu un", "boloss");
        // --- harcèlement ---
        add(Category.HARCELEMENT, 4, "je sais ou tu habites", "je vais te retrouver", "je vais publier tes",
                "on va te retrouver");
        // --- discrimination ---
        add(Category.DISCRIMINATION, 4, "sale arabe", "sale noir", "sale juif", "sale blanc", "negre", "negro",
                "bougnoule", "youpin", "pd", "tapette", "pedale", "zamel", "mongol", "sale handicape",
                "retourne dans ton pays", "gros porc", "grosse vache", "grosse truie");
    }

    /** Formes qui visent directement une personne (« t'es un… », « espèce de… », « sale… »). */
    private static final String[] DIRECTED = {
            " t es ", " tu es ", " vous etes ", " t etes ", " espece de ", " sale ", " toi le ", " toi la ",
            " pauvre ", " ya ", " enti ", " inti ", " ce docteur ", " ce medecin ", " ce mec ", " cette femme "};

    private ToxicityLexicon() {
    }

    public static Result analyze(String rawText) {
        String norm = TextNormalizer.normalize(rawText);
        String padded = " " + norm + " ";
        List<String> tokens = TextNormalizer.tokens(norm);
        Map<String, Match> found = new LinkedHashMap<>();
        for (Term t : TERMS) {
            boolean hit;
            if (t.prefix()) {
                hit = tokens.stream().anyMatch(tok -> tok.startsWith(t.text()));
            } else if (t.text().contains(" ")) {
                hit = padded.contains(" " + t.text() + " ");
            } else {
                hit = tokens.contains(t.text());
            }
            if (hit) {
                // une expression plus longue remplace ses parties (« ta gueule » ⊃ « gueule »)
                found.values().removeIf(m -> t.text().contains(m.term()) && m.severity() <= t.severity());
                boolean covered = found.values().stream().anyMatch(m -> m.term().contains(t.text()));
                if (!covered) {
                    found.put(t.text(), new Match(t.text(), t.category(), t.severity()));
                }
            }
        }
        boolean directed = false;
        for (String d : DIRECTED) {
            if (padded.contains(d)) { directed = true; break; }
        }
        boolean shouting = TextNormalizer.uppercaseRatio(rawText) > 0.6 || rawText.contains("!!!");
        List<Match> matches = new ArrayList<>(found.values());
        if (matches.isEmpty()) {
            return new Result(0, matches, directed, shouting);
        }
        int score = matches.stream().mapToInt(m -> points(m.severity())).max().orElse(0);
        score += Math.min(24, 8 * (matches.size() - 1));   // plusieurs termes offensants
        if (directed) score += 12;                          // attaque personnelle
        if (shouting) score += 6;                           // ton agressif (MAJUSCULES, !!!)
        return new Result(Math.min(100, score), matches, directed, shouting);
    }
}
