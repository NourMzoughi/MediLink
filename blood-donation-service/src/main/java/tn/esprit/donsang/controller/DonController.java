package tn.esprit.donsang.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.esprit.donsang.entity.Don;
import tn.esprit.donsang.entity.StatutDon;
import tn.esprit.donsang.dto.AnalyseStocksResponse;
import tn.esprit.donsang.service.AnalyseStocksService;
import tn.esprit.donsang.service.DonService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dons")
@RequiredArgsConstructor
@Tag(name = "Dons de sang", description = "Suivi des dons et éligibilité des donneurs")
public class DonController {

    private final DonService donService;
    private final AnalyseStocksService analyseStocksService;

    @GetMapping
    @Operation(summary = "Lister tous les dons")
    public List<Don> getAll() { return donService.findAll(); }

    @GetMapping("/{id}")
    @Operation(summary = "Détail d'un don")
    public Don getById(@PathVariable Long id) { return donService.findById(id); }

    @GetMapping("/donneur/{donneurId}")
    @Operation(summary = "Historique des dons d'un donneur")
    public List<Don> getByDonneur(@PathVariable Long donneurId) { return donService.findByDonneur(donneurId); }

    @GetMapping("/donneur/{donneurId}/eligibilite")
    @Operation(summary = "Vérifier si un donneur peut donner (56 jours depuis le dernier don)")
    public Map<String, Object> eligibilite(@PathVariable Long donneurId) {
        return donService.verifierEligibilite(donneurId);
    }

    @GetMapping("/analyse-ia")
    @Operation(summary = "Analyse IA des stocks de sang (recommandations ; règles métier si l'IA n'est pas configurée)")
    public AnalyseStocksResponse analyseIa() { return analyseStocksService.analyser(); }

    @GetMapping("/statistiques")
    @Operation(summary = "Nombre de dons effectués par groupe sanguin")
    public Map<String, Long> statistiques() { return donService.statistiquesParGroupe(); }

    @PatchMapping("/{id}/statut")
    @Operation(summary = "Changer le statut d'un don")
    public Don changerStatut(@PathVariable Long id, @RequestParam StatutDon statut) {
        return donService.changerStatut(id, statut);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un don")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        donService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
