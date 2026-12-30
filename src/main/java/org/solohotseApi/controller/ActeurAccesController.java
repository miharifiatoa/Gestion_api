package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.*;
import org.solohotseApi.entity.ActeurAcces;
import org.solohotseApi.service.AccesService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/acteurs/{idActeur}/acces")
@RequiredArgsConstructor
@Tag(name = "ActeurAcces", description = "Périmètre d'accès (programmes / localisations / groupements)")
public class ActeurAccesController {

    private final AccesService service;

    @GetMapping("/effectif")
    @Operation(summary = "Périmètre effectif (rôle ∪ acteur, avec expansion)")
    @PreAuthorize("hasAnyAuthority('ACTEUR_READ','ALL') or @accesGuard.isSelf(#idActeur, authentication)")
    public ResponseEntity<PerimetreDto> effectif(@PathVariable Long idActeur) {
        return ResponseEntity.ok(service.resolveEffectif(idActeur));
    }

    @GetMapping
    @Operation(summary = "Périmètre propre de l'acteur (hors rôle)")
    @PreAuthorize("hasAnyAuthority('ACTEUR_READ','ALL') or @accesGuard.isSelf(#idActeur, authentication)")
    public ResponseEntity<List<AccesEntryDto>> list(@PathVariable Long idActeur) {
        return ResponseEntity.ok(service.listActeurAcces(idActeur));
    }

    @GetMapping("/role")
    @Operation(summary = "Périmètre hérité du rôle")
    @PreAuthorize("hasAnyAuthority('ACTEUR_READ','ALL') or @accesGuard.isSelf(#idActeur, authentication)")
    public ResponseEntity<List<AccesEntryDto>> roleAcces(@PathVariable Long idActeur) {
        return ResponseEntity.ok(service.listRoleAcces(idActeur));
    }

    @PutMapping
    @Operation(summary = "Remplacer le périmètre acteur")
    @PreAuthorize("hasAnyAuthority('ACTEUR_WRITE','ALL')")
    public ResponseEntity<Void> replace(@PathVariable Long idActeur,
                                        @RequestBody List<AccesWriteRequest> reqs,
                                        @AuthenticationPrincipal Long me) {
        service.replaceActeurAcces(idActeur, reqs, me);
        return ResponseEntity.noContent().build();
    }

    @PostMapping
    @Operation(summary = "Ajouter une entrée de périmètre")
    @PreAuthorize("hasAnyAuthority('ACTEUR_WRITE','ALL')")
    public ResponseEntity<AccesEntryDto> add(@PathVariable Long idActeur,
                                             @RequestBody AccesWriteRequest req,
                                             @AuthenticationPrincipal Long me) {
        return ResponseEntity.ok(service.addActeurAcces(idActeur, req, me));
    }

    @DeleteMapping("/{type}/{idCible}")
    @Operation(summary = "Retirer une entrée de périmètre")
    @PreAuthorize("hasAnyAuthority('ACTEUR_WRITE','ALL')")
    public ResponseEntity<Void> remove(@PathVariable Long idActeur,
                                       @PathVariable ActeurAcces.TypeAcces type,
                                       @PathVariable Long idCible) {
        service.removeActeurAcces(idActeur, type, idCible);
        return ResponseEntity.noContent().build();
    }
}