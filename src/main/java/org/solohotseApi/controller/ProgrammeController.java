package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Programme;
import org.solohotseApi.security.ScopeService;
import org.solohotseApi.service.ProgrammeService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/programmes")
@RequiredArgsConstructor
@Tag(name = "Programme", description = "Gestion des Programme")
public class ProgrammeController {

    private final ProgrammeService service;
    private final ScopeService scope;

    @GetMapping
    @Operation(summary = "Lister tous les Programme")
    public ResponseEntity<List<Programme>> getAll() {
        return ResponseEntity.ok(scope.programmes(service.getAll()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtenir un Programme par ID")
    public ResponseEntity<Programme> getById(@PathVariable Long id) {
        scope.requireProgramme(id);
        return ResponseEntity.ok(service.getById(id));
    }

    @PostMapping
    @Operation(summary = "Créer un Programme")
    public ResponseEntity<Programme> create(@RequestBody Programme entity) {

        return ResponseEntity.ok(service.create(entity));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier un Programme")
    public ResponseEntity<Programme> update(@PathVariable Long id, @RequestBody Programme entity) {
        scope.requireProgramme(id);
        return ResponseEntity.ok(service.update(id, entity));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un Programme")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        scope.requireProgramme(id);
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
