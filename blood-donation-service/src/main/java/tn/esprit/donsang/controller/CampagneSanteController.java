package tn.esprit.donsang.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.esprit.donsang.entity.*;
import tn.esprit.donsang.service.CampagneSanteService;
import tn.esprit.donsang.service.DonService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/campagnes")
@RequiredArgsConstructor
@Tag(name = "Campagnes de santé", description = "Gestion des campagnes (don de sang, vaccination, dépistage...)")
public class CampagneSanteController {

    private final CampagneSanteService campagneService;
    private final DonService donService;

    @GetMapping
    @Operation(summary = "Lister les campagnes (filtre optionnel par type)")
    public List<CampagneSante> getAll(@RequestParam(required = false) TypeCampagne type) {
        return type == null ? campagneService.findAll() : campagneService.findByType(type);
    }

    @GetMapping("/actives")
    @Operation(summary = "Campagnes en cours aujourd'hui")
    public List<CampagneSante> getActives() { return campagneService.findActives(); }

    @GetMapping("/{id}")
    @Operation(summary = "Détail d'une campagne")
    public CampagneSante getById(@PathVariable Long id) { return campagneService.findById(id); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer une campagne")
    public CampagneSante create(@Valid @RequestBody CampagneSante campagne) {
        return campagneService.create(campagne);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier une campagne")
    public CampagneSante update(@PathVariable Long id, @Valid @RequestBody CampagneSante campagne) {
        return campagneService.update(id, campagne);
    }

    @PatchMapping("/{id}/statut")
    @Operation(summary = "Changer le statut d'une campagne")
    public CampagneSante changerStatut(@PathVariable Long id, @RequestParam StatutCampagne statut) {
        return campagneService.changerStatut(id, statut);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer une campagne")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        campagneService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/progression")
    @Operation(summary = "Progression de la campagne (dons effectués / objectif)")
    public Map<String, Object> progression(@PathVariable Long id) { return campagneService.progression(id); }

    @GetMapping("/{id}/dons")
    @Operation(summary = "Dons d'une campagne")
    public List<Don> donsDeLaCampagne(@PathVariable Long id) { return donService.findByCampagne(id); }

    @PostMapping("/{id}/dons")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Enregistrer un don dans une campagne")
    public Don enregistrerDon(@PathVariable Long id, @Valid @RequestBody Don don) {
        return donService.enregistrerDon(id, don);
    }
}
