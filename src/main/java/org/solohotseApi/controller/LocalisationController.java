package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Localisation;
import org.solohotseApi.entity.NiveauLocalisation;
import org.solohotseApi.repository.LocalisationRepository;
import org.solohotseApi.repository.NiveauLocalisationRepository;
import org.solohotseApi.security.ScopeService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Localisation", description = "Gestion des Localisation")
public class LocalisationController {

    private final NiveauLocalisationRepository niveauLocalisationRepository;
    private final LocalisationRepository localisationRepository;
    private final ScopeService scope;

    @GetMapping("/localisation")
    @Operation(summary = "Lister tous les Localisation")
    public ResponseEntity<List<Localisation>> getAll() {
        return ResponseEntity.ok(scope.localisations(localisationRepository.findAllWithNiveau()));
    }

    @GetMapping("/localisation/{id}")
    @Operation(summary = "Obtenir un Localisation par ID")
    public ResponseEntity<Localisation> getById(@PathVariable Long id) {
        scope.requireLocalisation(id);
        Localisation loc = localisationRepository.findByIdWithNiveau(id)
                .orElseThrow(() -> new RuntimeException("Localisation non trouvée id: " + id));
        return ResponseEntity.ok(loc);
    }

    @PostMapping("/niveau-localisations/{idNiveau}/localisation")
    @Operation(summary = "Créer un Localisation lié à un Niveau")
    public ResponseEntity<Localisation> create(
            @PathVariable Long idNiveau,
            @RequestBody Localisation localisation
    ) {
        NiveauLocalisation niveau = niveauLocalisationRepository.findById(idNiveau)
                .orElseThrow(() -> new RuntimeException("Niveau localisation non trouvé id: " + idNiveau));

        localisation.setIdLocalisation(null);
        localisation.setNiveau(niveau);

        Localisation parent = resolveParent(localisation.getLocalisationParent(), niveau);
        if (parent == null && !scope.get().global()) {
            throw new AccessDeniedException("Création à la racine réservée à l'accès global");
        }
        localisation.setLocalisationParent(parent);

        Localisation saved = localisationRepository.save(localisation);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/localisation/{id}")
    @Operation(summary = "Modifier un Localisation")
    public ResponseEntity<Localisation> update(@PathVariable Long id, @RequestBody Localisation entity) {
        scope.requireLocalisation(id);
        Localisation existing = localisationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Localisation non trouvée"));
        existing.setNomLocalisation(entity.getNomLocalisation());
        if (entity.getLocalisationParent() != null && entity.getLocalisationParent().getIdLocalisation() != null) {
            existing.setLocalisationParent(resolveParent(entity.getLocalisationParent(), existing.getNiveau()));
        }
        return ResponseEntity.ok(localisationRepository.save(existing));
    }

    @DeleteMapping("/localisation/{id}")
    @Operation(summary = "Supprimer un Localisation")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        scope.requireLocalisation(id);
        localisationRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    private Localisation resolveParent(Localisation sent, NiveauLocalisation niveau) {
        if (sent == null || sent.getIdLocalisation() == null) return null;
        Localisation parent = localisationRepository.findByIdWithNiveau(sent.getIdLocalisation())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Localisation parente introuvable"));
        int ordreParent = parent.getNiveau().getOrdre().intValue();
        if (ordreParent != niveau.getOrdre().intValue() - 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Le parent doit être du niveau d'ordre " + (niveau.getOrdre().intValue() - 1));
        }
        scope.requireLocalisation(parent.getIdLocalisation());   // on ne crée que sous une zone de son périmètre
        return parent;
    }
}