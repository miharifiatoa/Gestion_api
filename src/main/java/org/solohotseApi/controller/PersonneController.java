package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Personne;
import org.solohotseApi.service.PersonneService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/personnes")
@RequiredArgsConstructor
@Tag(name = "Personne", description = "Gestion des Personne")
public class PersonneController {

    private final PersonneService service;

    @GetMapping
    @Operation(summary = "Lister tous les Personne")
    public ResponseEntity<List<Personne>> getAll() {
        return ResponseEntity.ok(service.getAll());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtenir un Personne par ID")
    public ResponseEntity<Personne> getById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @PostMapping
    @Operation(summary = "Créer un Personne")
    public ResponseEntity<Personne> create(@RequestBody Personne entity) {
        return ResponseEntity.ok(service.create(entity));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier un Personne")
    public ResponseEntity<Personne> update(@PathVariable Long id, @RequestBody Personne entity) {
        return ResponseEntity.ok(service.update(id, entity));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un Personne")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
