package tn.esprit.donsang.service;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tn.esprit.donsang.dto.AnalyseStocksResponse;
import tn.esprit.donsang.entity.CampagneSante;
import tn.esprit.donsang.entity.StatutCampagne;
import tn.esprit.donsang.entity.TypeCampagne;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Métier avancé : analyse IA des stocks de sang.
 *
 * 1. Les règles métier calculent toujours des alertes (groupes en pénurie, campagnes en retard).
 * 2. Si une clé d'API IA est configurée (BLOOD_AI_API_KEY), les statistiques et les campagnes en cours
 *    sont envoyées à une IA générative compatible OpenAI (Gemini par défaut, comme le forum) qui rédige
 *    des recommandations.
 * 3. Sans clé, ou si l'IA ne répond pas, l'analyse est rédigée par les règles : la démo marche toujours.
 *
 * Aucune donnée personnelle (identifiant de donneur) n'est envoyée à l'IA : seulement des totaux.
 */
@Slf4j
@Service
public class AnalyseStocksService {

    /** Groupes les plus demandés : O− donneur universel, O+ le plus fréquent. */
    static final List<String> GROUPES_PRIORITAIRES = List.of("O_NEGATIF", "O_POSITIF");
    /** En dessous de ce nombre de dons effectués, un groupe est considéré en pénurie. */
    static final long SEUIL_PENURIE = 2;

    static final String SYSTEM_PROMPT = """
            Tu es l'assistant de planification des collectes de MediLink.
            On te donne uniquement des totaux anonymes de dons effectués par groupe et des indicateurs de campagnes.
            Rédige en français une analyse courte (120 à 200 mots) pour l'administrateur, avec :
            📊 État des stocks — groupes en pénurie et groupes suffisants ;
            🎯 Priorités — 2 à 4 actions concrètes (campagne ciblée, relance des donneurs, lieu) ;
            📅 Campagnes — avis sur les campagnes en cours et leur progression.
            Ces chiffres sont des dons enregistrés, pas un inventaire clinique. N'émets aucun avis d'éligibilité ni recommandation médicale.
            Ne cite que les chiffres fournis et n'invente aucun lieu ni donnée personnelle. Texte simple avec puces « - ».
            """;

    private final DonService donService;
    private final CampagneSanteService campagneService;
    private final String apiKey;
    private final String model;
    private final String provider;
    private final RestClient ia;

    public AnalyseStocksService(DonService donService, CampagneSanteService campagneService,
                                @Value("${blood-donation.ai.base-url:https://generativelanguage.googleapis.com/v1beta/openai}") String baseUrl,
                                @Value("${blood-donation.ai.api-key:}") String apiKey,
                                @Value("${blood-donation.ai.model:gemini-flash-latest}") String model,
                                @Value("${blood-donation.ai.timeout-seconds:30}") int timeoutSeconds) {
        this.donService = donService;
        this.campagneService = campagneService;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        String url = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
        this.provider = url.contains("generativelanguage.googleapis") ? "gemini" : url.contains("groq") ? "groq" : "ia";
        if (this.apiKey.isEmpty() || url.isEmpty()) {
            this.ia = null;
        } else {
            SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
            f.setConnectTimeout(8_000);
            f.setReadTimeout(timeoutSeconds * 1_000);
            this.ia = RestClient.builder().baseUrl(url).requestFactory(f).build();
        }
    }

    public boolean iaConfiguree() { return ia != null; }

    public AnalyseStocksResponse analyser() {
        Map<String, Long> stats = donService.statistiquesParGroupe();
        List<String> campagnes = campagnesEnCours();
        List<String> alertes = alertes(stats, campagnes);

        String moteur = "regles";
        String analyse = null;
        if (ia != null) {
            try {
                analyse = demanderIa(prompt(stats, campagnes, alertes));
                moteur = provider;
            } catch (RuntimeException ex) {
                log.warn("Analyse IA indisponible ({}), utilisation des règles", ex.getClass().getSimpleName());
            }
        }
        if (analyse == null || analyse.isBlank()) analyse = analyseParRegles(stats, alertes);
        return new AnalyseStocksResponse(moteur, analyse.trim(), alertes, stats, LocalDateTime.now());
    }

    /** Campagnes de don de sang ouvertes, avec leur progression, sous forme de lignes lisibles. */
    List<String> campagnesEnCours() {
        List<String> lignes = new ArrayList<>();
        for (CampagneSante c : campagneService.findAll()) {
            if (c.getType() != TypeCampagne.DON_DE_SANG
                    || c.getStatut() == StatutCampagne.TERMINEE || c.getStatut() == StatutCampagne.ANNULEE) continue;
            Map<String, Object> p = campagneService.progression(c.getId());
            String objectif = c.getObjectifDons() == null ? "sans objectif"
                    : p.get("donsEffectues") + "/" + c.getObjectifDons() + " dons (" + p.get("pourcentage") + " %)";
            lignes.add(c.getTitre() + " à " + c.getLieu() + ", " + c.getStatut() + ", du " + c.getDateDebut()
                    + " au " + c.getDateFin() + ", " + objectif);
        }
        return lignes;
    }

    /** Règles métier : pénuries et campagnes en retard. */
    static List<String> alertes(Map<String, Long> stats, List<String> campagnes) {
        List<String> alertes = new ArrayList<>();
        for (String g : GROUPES_PRIORITAIRES) {
            long n = stats.getOrDefault(g, 0L);
            if (n < SEUIL_PENURIE) alertes.add("Pénurie " + libelle(g) + " : " + n + " don(s) effectué(s), groupe prioritaire");
        }
        stats.forEach((g, n) -> {
            if (!GROUPES_PRIORITAIRES.contains(g) && n == 0) alertes.add("Aucun don " + libelle(g));
        });
        for (String c : campagnes) {
            var m = java.util.regex.Pattern.compile("\\((\\d+) %\\)").matcher(c);
            if (m.find() && Integer.parseInt(m.group(1)) < 50) alertes.add("Campagne en retard (< 50 %) : " + c);
        }
        if (campagnes.isEmpty()) alertes.add("Aucune campagne de don de sang ouverte");
        return alertes;
    }

    static String analyseParRegles(Map<String, Long> stats, List<String> alertes) {
        long total = stats.values().stream().mapToLong(Long::longValue).sum();
        String plusBas = stats.entrySet().stream().min(Map.Entry.comparingByValue()).map(e -> libelle(e.getKey())).orElse("—");
        String plusHaut = stats.entrySet().stream().max(Map.Entry.comparingByValue()).map(e -> libelle(e.getKey())).orElse("—");
        StringBuilder sb = new StringBuilder();
        sb.append("📊 État des stocks\n- ").append(total).append(" don(s) effectué(s) au total.\n")
          .append("- Groupe le plus collecté : ").append(plusHaut).append(" ; le plus faible : ").append(plusBas).append(".\n\n");
        sb.append("🎯 Priorités\n");
        if (alertes.isEmpty()) {
            sb.append("- Aucun signal d'alerte : maintenir le rythme des campagnes.\n");
        } else {
            alertes.stream().limit(4).forEach(a -> sb.append("- ").append(a).append(".\n"));
            sb.append("- Relancer les donneurs éligibles (dernier don il y a plus de ")
              .append(DonService.DELAI_MIN_JOURS).append(" jours), en priorité O− (donneur universel).\n");
        }
        sb.append("\n(Analyse par règles : configurez BLOOD_AI_API_KEY pour une analyse par l'IA.)");
        return sb.toString();
    }

    static String prompt(Map<String, Long> stats, List<String> campagnes, List<String> alertes) {
        StringBuilder sb = new StringBuilder("Date : ").append(LocalDate.now()).append("\nDons effectués par groupe sanguin :\n");
        stats.forEach((g, n) -> sb.append("- ").append(libelle(g)).append(" : ").append(n).append('\n'));
        sb.append("Campagnes de don de sang ouvertes :\n");
        if (campagnes.isEmpty()) sb.append("- aucune\n");
        // Le fournisseur ne reçoit ni les titres, ni les lieux, ni les textes libres.
        sb.append("- Nombre de campagnes ouvertes : ").append(campagnes.size()).append('\n');
        long retard = alertes.stream().filter(a -> a.startsWith("Campagne en retard")).count();
        sb.append("- Nombre de campagnes dont la progression est inférieure à 50 % : ").append(retard).append('\n');
        return sb.toString();
    }

    private String demanderIa(String prompt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("temperature", 0.4);
        body.put("max_tokens", "gemini".equals(provider) ? 4000 : 1200);
        if ("gemini".equals(provider)) body.put("reasoning_effort", "low");
        body.put("messages", List.of(
                Map.of("role", "system", "content", SYSTEM_PROMPT),
                Map.of("role", "user", "content", prompt)));
        JsonNode res = ia.post().uri("/chat/completions")
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        String texte = res == null ? null : res.path("choices").path(0).path("message").path("content").asText(null);
        if (texte == null || texte.isBlank()) throw new IllegalStateException("Réponse IA vide");
        return texte.replace("**", "");
    }

    static String libelle(String groupe) {
        return groupe.replace("_POSITIF", "+").replace("_NEGATIF", "−");
    }
}
