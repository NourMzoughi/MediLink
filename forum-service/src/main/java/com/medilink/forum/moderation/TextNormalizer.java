package com.medilink.forum.moderation;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Chaîne de traitement NLP du texte des commentaires (français, darija en lettres latines, arabe) :
 * <ol>
 *   <li>normalisation : minuscules, accents retirés, « leetspeak » (c0nn4rd → connard, @ → a, $ → s),
 *       lettres répétées réduites (connnnard → connard), lettres séparées recollées (c.o.n.n.a.r.d → connard) ;</li>
 *   <li>tokenisation (mots latins et arabes) ;</li>
 *   <li>mots vides retirés, racinisation française légère (idiots → idiot, débiles → debil) ;</li>
 *   <li>caractéristiques pour le modèle : unigrammes, bigrammes de mots et n-grammes de caractères (3 à 5),
 *       ces derniers résistant aux fautes et aux déformations volontaires.</li>
 * </ol>
 */
public final class TextNormalizer {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern SPACED_LETTERS = Pattern.compile("\\b(?:[a-z][.\\-_*\\s]){2,}[a-z]\\b");
    private static final Pattern REPEATS = Pattern.compile("([a-z])\\1{2,}");
    private static final Pattern TOKEN = Pattern.compile("[a-z0-9]+|[\\u0600-\\u06FF]+");
    private static final Pattern ARABIC_DIACRITICS = Pattern.compile("[\\u064B-\\u065F\\u0670\\u0640]");

    /** Mots vides : très fréquents, sans valeur pour distinguer un propos toxique. */
    static final Set<String> STOPWORDS = Set.of(
            "le", "la", "les", "l", "un", "une", "des", "du", "de", "d", "et", "ou", "a", "au", "aux", "en", "dans",
            "sur", "pour", "par", "avec", "sans", "que", "qui", "quoi", "ce", "cet", "cette", "ces", "se", "sa", "son",
            "ses", "mon", "ma", "mes", "ton", "ta", "tes", "notre", "nos", "votre", "vos", "leur", "leurs", "il", "elle",
            "ils", "elles", "on", "nous", "je", "j", "me", "m", "moi", "y", "ne", "n", "pas", "plus", "est", "sont",
            "suis", "es", "etre", "ai", "as", "avons", "avez", "ont", "avoir", "c", "s", "qu", "si", "mais", "donc",
            "car", "ni", "tout", "tous", "toute", "toutes", "tres", "bien", "aussi", "comme", "deja", "encore",
            "the", "an", "of", "to", "and", "is", "are", "you");

    // le leetspeak n'est appliqué qu'à l'intérieur des mots (4 tests, 10 mg restent des nombres)
    private static final char[][] LEET = { {'0', 'o'}, {'1', 'i'}, {'3', 'e'}, {'4', 'a'}, {'5', 's'}, {'7', 't'}, {'@', 'a'}, {'$', 's'}, {'€', 'e'} };

    private TextNormalizer() {
    }

    /** Texte normalisé, prêt pour la recherche de termes et la tokenisation. */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String s = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        s = DIACRITICS.matcher(s).replaceAll("");
        s = ARABIC_DIACRITICS.matcher(s).replaceAll("");
        s = s.replace('’', '\'').replace('œ', 'o');
        s = deLeet(s);
        // c.o.n.n.a.r.d / c o n n a r d → connard
        var m = SPACED_LETTERS.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, m.group().replaceAll("[.\\-_*\\s]", ""));
        }
        m.appendTail(sb);
        s = REPEATS.matcher(sb.toString()).replaceAll("$1$1");
        return s.replaceAll("[^a-z0-9\\u0600-\\u06FF']+", " ").replace('\'', ' ').replaceAll("\\s+", " ").trim();
    }

    private static String deLeet(String s) {
        char[] c = s.toCharArray();
        for (int i = 0; i < c.length; i++) {
            boolean letterBefore = i > 0 && Character.isLetter(c[i - 1]);
            boolean letterAfter = i + 1 < c.length && Character.isLetter(c[i + 1]);
            if (!(letterBefore || letterAfter)) {
                continue;
            }
            for (char[] pair : LEET) {
                if (c[i] == pair[0]) {
                    c[i] = pair[1];
                    break;
                }
            }
        }
        return new String(c);
    }

    /** Tous les mots du texte normalisé (mots vides compris : utile pour les expressions). */
    public static List<String> tokens(String normalized) {
        List<String> out = new ArrayList<>();
        var m = TOKEN.matcher(normalized);
        while (m.find()) {
            out.add(m.group());
        }
        return out;
    }

    /** Racinisation française légère (suffixes de pluriel, de genre et de verbe les plus courants). */
    public static String stem(String w) {
        if (w.length() <= 4 || !w.chars().allMatch(ch -> ch >= 'a' && ch <= 'z')) {
            return w;
        }
        for (String suffix : new String[] {"ements", "ement", "ations", "ation", "euses", "euse", "eux", "ees", "es",
                "ee", "er", "ez", "ent", "s", "e", "x"}) {
            if (w.endsWith(suffix) && w.length() - suffix.length() >= 4) {
                return w.substring(0, w.length() - suffix.length());
            }
        }
        return w;
    }

    /**
     * Caractéristiques du modèle : racines (sans mots vides), bigrammes de racines et n-grammes de caractères 3 à 5
     * de chaque mot (préfixés pour ne pas se confondre avec les mots).
     */
    public static List<String> features(String text) {
        List<String> words = tokens(normalize(text));
        List<String> stems = new ArrayList<>();
        for (String w : words) {
            if (!STOPWORDS.contains(w) && w.length() > 1) {
                stems.add(stem(w));
            }
        }
        List<String> f = new ArrayList<>(stems.size() * 6);
        for (int i = 0; i < stems.size(); i++) {
            f.add("w:" + stems.get(i));
            if (i + 1 < stems.size()) {
                f.add("b:" + stems.get(i) + "_" + stems.get(i + 1));
            }
        }
        for (String w : words) {
            if (w.length() < 3) {
                continue;
            }
            String padded = "^" + w + "$";
            for (int n = 3; n <= 5; n++) {
                for (int i = 0; i + n <= padded.length(); i++) {
                    f.add("c:" + padded.substring(i, i + n));
                }
            }
        }
        return f;
    }

    /** Part de lettres en MAJUSCULES (crier), sur les textes d'au moins 12 lettres. */
    public static double uppercaseRatio(String text) {
        if (text == null) return 0;
        long letters = text.chars().filter(Character::isLetter).count();
        if (letters < 12) return 0;
        long upper = text.chars().filter(Character::isUpperCase).count();
        return (double) upper / letters;
    }
}
