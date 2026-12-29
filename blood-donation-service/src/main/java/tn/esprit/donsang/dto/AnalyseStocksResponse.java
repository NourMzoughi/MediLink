package tn.esprit.donsang.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Résultat de l'analyse IA des stocks de sang.
 *
 * @param moteur       « gemini » (ou autre fournisseur IA) si l'IA a répondu, sinon « regles »
 * @param analyse      texte de recommandations (généré par l'IA ou par les règles)
 * @param alertes      alertes calculées par les règles métier (toujours présentes, indépendantes de l'IA)
 * @param statistiques dons effectués par groupe sanguin, envoyés à l'IA
 * @param genereLe     date de l'analyse
 */
public record AnalyseStocksResponse(String moteur, String analyse, List<String> alertes,
                                    Map<String, Long> statistiques, LocalDateTime genereLe) {
}
