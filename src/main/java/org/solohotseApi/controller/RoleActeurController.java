package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.ActeurDto.RoleDto;
import org.solohotseApi.service.RoleActeurService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/role-acteurs")
@RequiredArgsConstructor
@Tag(name = "RoleActeur", description = "Gestion des RoleActeur")
public class RoleActeurController {

    private final RoleActeurService service;

    @GetMapping
    @Operation(summary = "Lister tous les RoleActeur avec scopes")
    public ResponseEntity<List<RoleDto>> getAll() {
        return ResponseEntity.ok(service.getAll());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtenir un RoleActeur par ID")
    public ResponseEntity<RoleDto> getById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @GetMapping("/code/{code}")
    @Operation(summary = "Obtenir un RoleActeur par code (ADMIN, ACTOR, ...)")
    public ResponseEntity<RoleDto> getByCode(@PathVariable String code) {
        return ResponseEntity.ok(service.getByCode(code));
    }

    @PostMapping
    @Operation(summary = "Créer un RoleActeur")
    public ResponseEntity<RoleDto> create(@RequestBody RoleDto in) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(in));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier un RoleActeur")
    public ResponseEntity<RoleDto> update(@PathVariable Long id, @RequestBody RoleDto in) {
        return ResponseEntity.ok(service.update(id, in));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un RoleActeur")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/permissions")
    @Operation(summary = "Remplacer les permissions d'un rôle")
    public ResponseEntity<RoleDto> setPermissions(@PathVariable Long id, @RequestBody Set<String> perms) {
        return ResponseEntity.ok(service.setPermissions(id, perms));
    }

    @PutMapping("/{id}/acces")
    @Operation(summary = "Modifier le périmètre d'accès d'un rôle")
    public ResponseEntity<RoleDto> setAcces(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setAcces(id, body));
    }
}