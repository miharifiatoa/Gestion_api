package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.ActeurAcces;
import org.solohotseApi.repository.ActeurAccesRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * F-09 : liste les acteurs disposant d'un accès à une cible (PROGRAMME,
 * LOCALISATION, GROUPEMENT, NIVEAU, ACTIVITE). Le sens inverse de
 * {@code /api/acteurs/{id}/acces} (cibles d'un acteur).
 */
@RestController
@RequestMapping("/api/acteurs/acces")
@RequiredArgsConstructor
@Tag(name = "Acteur — accès", description = "Périmètres par cible")
public class ActeurCiblesController {

    private final ActeurAccesRepository acteurAccesRepository;

    @GetMapping("/cibles/{type}/{idCible}/acteurs")
    @Operation(summary = "Acteurs ayant un accès à la cible {type}/{idCible} (ids)")
    @PreAuthorize("hasAnyAuthority('ACTEUR_READ','ALL')")
    public ResponseEntity<?> acteursParCible(@PathVariable String type,
                                             @PathVariable Long idCible) {
        ActeurAcces.TypeAcces typeAcces;
        try {
            typeAcces = ActeurAcces.TypeAcces.valueOf(type);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message",
                    "Type de cible invalide : " + type
                    + " (PROGRAMME, LOCALISATION, GROUPEMENT, NIVEAU, ACTIVITE)"));
        }
        List<Long> ids = acteurAccesRepository.findActeurIdsByTypeAccesAndIdCible(typeAcces, idCible);
        return ResponseEntity.ok(Map.of("acteurIds", ids));
    }
}
