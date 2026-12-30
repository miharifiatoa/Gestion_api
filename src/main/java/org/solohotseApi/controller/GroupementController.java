package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Groupement;
import org.solohotseApi.entity.Localisation;
import org.solohotseApi.repository.GroupementRepository;
import org.solohotseApi.repository.LocalisationRepository;
import org.solohotseApi.security.ScopeService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Groupement", description = "Gestion des Groupement")
public class GroupementController {

    private final GroupementRepository groupementRepository;
    private final LocalisationRepository localisationRepository;
    private final ScopeService scope;

    @GetMapping("/groupements")
    @Operation(summary = "Lister tous les Groupement")
    public ResponseEntity<List<Groupement>> getAll() {
        return ResponseEntity.ok(scope.groupements(groupementRepository.findAllWithLocalisation()));
    }

    @GetMapping("/groupements/{id}")
    @Operation(summary = "Obtenir un Groupement par ID")
    public ResponseEntity<Groupement> getById(@PathVariable Long id) {
        scope.requireGroupement(id);
        Groupement g = groupementRepository.findByIdWithLocalisation(id)
                .orElseThrow(() -> new RuntimeException("Groupement non trouvé id: " + id));
        return ResponseEntity.ok(g);
    }

    @PostMapping("/localisations/{idLocalisation}/groupements")
    @Operation(summary = "Créer un Groupement lié à une Localisation")
    public ResponseEntity<Groupement> create(
            @PathVariable Long idLocalisation,
            @RequestBody Groupement entity) {
        scope.requireLocalisation(idLocalisation);
        Localisation localisation = localisationRepository.findById(idLocalisation)
                .orElseThrow(() -> new RuntimeException("Localisation non trouvée id: " + idLocalisation));

        entity.setIdGroupement(null);
        entity.setLocalisation(localisation);

        Groupement saved = groupementRepository.save(entity);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/groupements/{id}")
    @Operation(summary = "Modifier un Groupement")
    public ResponseEntity<Groupement> update(@PathVariable Long id, @RequestBody Groupement entity) {
        scope.requireGroupement(id);
        Groupement existing = groupementRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Groupement non trouvé"));
        existing.setNomGroupement(entity.getNomGroupement());
        return ResponseEntity.ok(groupementRepository.save(existing));
    }

    @DeleteMapping("/groupements/{id}")
    @Operation(summary = "Supprimer un Groupement")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        scope.requireGroupement(id);
        groupementRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}