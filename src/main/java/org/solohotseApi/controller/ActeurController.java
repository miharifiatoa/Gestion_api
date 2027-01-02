package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.solohotseApi.dto.ActeurDto;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.service.AccesService;
import org.solohotseApi.service.ActeurService;
import org.solohotseApi.service.AdminRepriseService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/acteurs")
@RequiredArgsConstructor
@Tag(name = "Acteur", description = "Gestion des acteurs et authentification")
public class ActeurController {

    private final ActeurService service;
    private final AdminRepriseService repriseService;
    private final AccesService accesService;
    private final org.solohotseApi.security.ScopeService scopeService;

    @GetMapping
    @Operation(summary = "Lister tous les acteurs (avec rôles + scopes)")
    @PreAuthorize("hasAnyAuthority('ACTEUR_READ','ALL')")
    public ResponseEntity<List<ActeurDto>> getAll(@AuthenticationPrincipal Long me) {
        boolean masquer = !scopeService.get().global();
        return ResponseEntity.ok(service.getAllWithScopes(me).stream()
                .map(d -> masquerPii(d, masquer))
                .toList());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtenir un acteur par ID (avec rôle + scopes)")
    @PreAuthorize("hasAnyAuthority('ACTEUR_READ','ALL') or #id == authentication.principal")
    public ResponseEntity<ActeurDto> getById(@PathVariable Long id,
                                             @AuthenticationPrincipal Long me) {
        if (!Boolean.TRUE.equals(service.isGlobal(me)) && !accesService.samePerimetre(me, id)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Acteur hors de votre périmètre");
        }
        return ResponseEntity.ok(masquerPii(service.getByIdWithScopes(id),
                !scopeService.get().global() && !java.util.Objects.equals(me, id)));
    }

    @PostMapping
    @Operation(summary = "Créer un acteur")
    @PreAuthorize("hasAnyAuthority('ACTEUR_WRITE','ALL')")
    public ResponseEntity<ActeurDto> create(@RequestBody Acteur entity) {
        log.info("Acteur reçu : nomUtilisateur={}, idRole={}",
                entity.getNomUtilisateur(),
                entity.getRole() != null ? entity.getRole().getIdRoleActeur() : entity.getIdRoleActeur());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(masquerPii(service.createDto(entity), !scopeService.get().global()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier un acteur")
    @PreAuthorize("hasAnyAuthority('ACTEUR_WRITE','ALL')")
    public ResponseEntity<ActeurDto> update(@PathVariable Long id,
                                            @AuthenticationPrincipal Long me,
                                            @RequestBody Acteur entity) {
        return ResponseEntity.ok(masquerPii(service.updateDto(id, entity),
                !scopeService.get().global() && !java.util.Objects.equals(me, id)));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un acteur")
    @PreAuthorize("hasAnyAuthority('ACTEUR_WRITE','ALL')")
    public ResponseEntity<?> delete(@PathVariable Long id) {
        try {
            service.delete(id);
            return ResponseEntity.noContent().build();
        } catch (org.springframework.web.server.ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(Map.of("message", e.getReason() != null ? e.getReason() : "Acteur introuvable"));
        } catch (IllegalStateException e) {
            // ex. dernier admin-sys
            return org.springframework.http.ResponseEntity
                    .status(org.springframework.http.HttpStatus.CONFLICT)
                    .body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/login")
    @Operation(summary = "Authentification d'un acteur")
    public ResponseEntity<ActeurDto> login(@RequestBody Map<String, String> credentials) {
        return ResponseEntity.ok(
                service.loginDto(credentials.get("nomUtilisateur"), credentials.get("motDePasse")));
    }

    @GetMapping("/par-role/{idRole}")
    @Operation(summary = "Lister les acteurs par rôle")
    @PreAuthorize("hasAnyAuthority('ACTEUR_READ','ALL')")
    public ResponseEntity<List<ActeurDto>> parRole(@PathVariable Long idRole,
                                                   @AuthenticationPrincipal Long me) {
        boolean masquer = !scopeService.get().global();
        return ResponseEntity.ok(service.listerParRoleDto(idRole, me).stream()
                .map(d -> masquerPii(d, masquer))
                .toList());
    }

    @PostMapping("/api/admin/reprise/apercu")
    @PreAuthorize("hasAnyAuthority('MEDIA_PUBLIER','ALL')")
    public Map<String, Integer> repriseApercu() {
        int n = repriseService.enqueueApercuPourPhotosSansApercu();
        return Map.of("photosEnfilees", n);
    }

    /** F-12 : masque CIN/téléphone du DTO si l'appelant n'a pas portée globale (ou n'est pas soi-même). */
    private ActeurDto masquerPii(ActeurDto d, boolean masquer) {
        if (d == null || !masquer || d.personne() == null) return d;
        return new ActeurDto(d.idActeur(), d.nomUtilisateur(), d.actif(), d.personne().masquee(),
                d.role(), d.localisationIds(), d.programmeIds(), d.groupementIds());
    }
}
