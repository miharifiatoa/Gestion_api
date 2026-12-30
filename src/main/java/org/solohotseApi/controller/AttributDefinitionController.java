package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.AttributDefinitionDto;
import org.solohotseApi.dto.AttributDefinitionDto.Anomalie;
import org.solohotseApi.entity.AttributDefinition;
import org.solohotseApi.repository.AttributDefinitionRepository;
import org.solohotseApi.repository.ValeurAttributRepository;
import org.solohotseApi.security.ScopeService;
import org.solohotseApi.service.AttributDefinitionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "AttributDefinition", description = "Gestion des AttributDefinition")
public class AttributDefinitionController {

    private final AttributDefinitionRepository repository;
    private final AttributDefinitionService service;
    private final ScopeService scope;
    private final ValeurAttributRepository valeurRepo;

    /* ═════════ Lecture ═════════ */

    @GetMapping("/attribut-definitions")
    @Operation(summary = "Lister les attributs du périmètre de l'acteur")
    @PreAuthorize("hasAnyAuthority('ATTRIBUT_READ','ATTRIBUT_WRITE','ALL')")
    @Transactional(readOnly = true)
    public ResponseEntity<List<AttributDefinitionDto>> getAll() {
        // Liste légère (activité chargée, valeurs non chargées), filtrée par périmètre.
        List<AttributDefinition> visibles = scope.attributs(repository.findAllWithActivite());
        return ResponseEntity.ok(visibles.stream().map(AttributDefinitionDto::from).toList());
    }

    @GetMapping("/attribut-definitions/{id}")
    @Operation(summary = "Obtenir un attribut par ID")
    @PreAuthorize("hasAnyAuthority('ATTRIBUT_READ','ATTRIBUT_WRITE','ALL')")
    public ResponseEntity<AttributDefinitionDto> getById(@PathVariable Long id) {
        scope.requireAttribut(id);
        return ResponseEntity.ok(service.getById(id));
    }

    @GetMapping("/activites/{idActivite}/attribut-definitions")
    @Operation(summary = "Lister les attributs d'une activité")
    @PreAuthorize("hasAnyAuthority('ATTRIBUT_READ','ATTRIBUT_WRITE','ALL')")
    public ResponseEntity<List<AttributDefinitionDto>> byActivite(@PathVariable Long idActivite) {
        scope.requireActivite(idActivite);
        return ResponseEntity.ok(service.getByActivite(idActivite));
    }

    /* ═════════ Écriture ═════════ */

    @PostMapping(
            value = "/activites/{idActivite}/attribut-definitions",
            consumes = { "application/json", "application/json;charset=UTF-8" },
            produces = "application/json")
    @Operation(summary = "Créer un attribut lié à une activité")
    @PreAuthorize("hasAnyAuthority('ATTRIBUT_WRITE','ALL')")
    public ResponseEntity<AttributDefinitionDto> create(
            @PathVariable Long idActivite,
            @RequestBody AttributDefinition entity) {
        scope.requireActivite(idActivite);
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(idActivite, entity));
    }

    @PutMapping("/attribut-definitions/{id}")
    @Operation(summary = "Modifier un attribut")
    @PreAuthorize("hasAnyAuthority('ATTRIBUT_WRITE','ALL')")
    public ResponseEntity<AttributDefinitionDto> update(@PathVariable Long id,
                                                        @RequestBody AttributDefinition entity) {
        scope.requireAttribut(id);

        AttributDefinition cur = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attribut introuvable : " + id));

        // La portée est figée dès qu'il existe des valeurs.
        if (entity.getPortee() != null && entity.getPortee() != cur.getPortee()
                && valeurRepo.existsByAttributIdAttribut(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La portée ne peut plus changer : des valeurs existent déjà pour cet attribut");
        }

        // Champs absents du JSON : on garde la valeur actuelle.
        if (entity.getPortee() == null) entity.setPortee(cur.getPortee());
        if (entity.getRequis() == null) entity.setRequis(cur.getRequis());
        if (entity.getTypeTitre() == null) entity.setTypeTitre(cur.getTypeTitre());
        if (entity.getTypeDonnee() == null) entity.setTypeDonnee(cur.getTypeDonnee());

        return ResponseEntity.ok(service.update(id, entity));
    }

    @DeleteMapping("/attribut-definitions/{id}")
    @Operation(summary = "Supprimer un attribut (et ses valeurs)")
    @PreAuthorize("hasAnyAuthority('ATTRIBUT_WRITE','ALL')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        scope.requireAttribut(id);
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    /* ═════════ Contrôles de qualité ═════════ */

    @GetMapping("/attribut-definitions/{id}/valeurs-invalides")
    @Operation(summary = "Valeurs existantes qui ne respectent plus le type, le format ou les bornes")
    @PreAuthorize("hasAnyAuthority('ATTRIBUT_READ','ATTRIBUT_WRITE','ALL')")
    public ResponseEntity<List<Anomalie>> valeursInvalides(@PathVariable Long id) {
        scope.requireAttribut(id);
        return ResponseEntity.ok(service.valeursInvalides(id));
    }

    @GetMapping("/attribut-definitions/{id}/manquants")
    @Operation(summary = "Bénéficiaires sans valeur pour un attribut requis")
    @PreAuthorize("hasAnyAuthority('ATTRIBUT_READ','ATTRIBUT_WRITE','ALL')")
    public ResponseEntity<List<Anomalie>> manquants(@PathVariable Long id) {
        scope.requireAttribut(id);
        return ResponseEntity.ok(service.manquants(id));
    }
}