package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.service.AdminRepriseService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * F-21 : la route de reprise des aperçus était doublée sous
 * {@code /api/acteurs/api/admin/reprise/apercu} (préfixe de classe + chemin
 * absolu de méthode). Elle vit désormais à sa place normale :
 * {@code POST /api/admin/reprise/apercu} — même garde de permission
 * ({@code MEDIA_PUBLIER}) et règle URL STAFF_ONLY par défaut inchangée.
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@Tag(name = "Admin", description = "Opérations d'administration")
public class AdminRepriseController {

    private final AdminRepriseService repriseService;

    @PostMapping("/reprise/apercu")
    @Operation(summary = "Ré-enfile la génération des aperçus manquants (retour : photosEnfilees)")
    @PreAuthorize("hasAnyAuthority('MEDIA_PUBLIER','ALL')")
    public Map<String, Integer> repriseApercu() {
        int n = repriseService.enqueueApercuPourPhotosSansApercu();
        return Map.of("photosEnfilees", n);
    }
}
