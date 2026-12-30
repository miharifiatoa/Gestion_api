package org.solohotseApi.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.media.MediaTarifDto;
import org.solohotseApi.entity.Licence;
import org.solohotseApi.entity.MediaTarif;
import org.solohotseApi.entity.MediaTarifHistorique;
import org.solohotseApi.entity.TarifBase;
import org.solohotseApi.service.MediaPriceResolver;       // ⬅️ AJOUTER
import org.solohotseApi.service.TarifService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController @RequiredArgsConstructor
public class TarifController {
    private final TarifService tarifService;
    private final MediaPriceResolver priceResolver;

    public record TarifReq(@NotNull @DecimalMin("0.00") BigDecimal prixBase,
                           @Size(min = 3, max = 3) String devise, Boolean enVente) {}

    @GetMapping("/api/licences") public List<Licence> licences() { return tarifService.licences(); }

    @GetMapping("/api/media/{id}/prix")
    public TarifService.Prix prix(@PathVariable Long id, @RequestParam(defaultValue = "WEB") String licence) {
        return tarifService.calculer(id, licence);
    }
    @GetMapping("/api/media/{id}/tarif")
    @Transactional(readOnly = true)
    public ResponseEntity<MediaTarifDto> getTarif(@PathVariable Long id) {
        return tarifService.getTarif(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/api/media/{id}/tarif")
    @PreAuthorize("hasAnyAuthority('TARIF_WRITE','ALL')")
    public MediaTarif fixer(@PathVariable Long id, @RequestBody @Valid TarifReq req) {
        return tarifService.fixer(id, req.prixBase(), req.devise(), req.enVente());
    }

    @DeleteMapping("/api/media/{id}/tarif")
    @PreAuthorize("hasAnyAuthority('TARIF_WRITE','ALL')")
    public ResponseEntity<Void> retablir(@PathVariable Long id) {
        tarifService.retablirTarifBase(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/media/{id}/tarif/historique")
    @PreAuthorize("hasAnyAuthority('TARIF_READ','TARIF_WRITE','ALL')")
    public List<MediaTarifHistorique> historique(@PathVariable Long id) { return tarifService.historique(id); }

    @GetMapping("/api/tarifs-base")
    @PreAuthorize("hasAnyAuthority('TARIF_READ','TARIF_WRITE','ALL')")
    public List<TarifBase> grille() { return tarifService.grille(); }

    @PutMapping("/api/tarifs-base/{type}")
    @PreAuthorize("hasAnyAuthority('TARIF_WRITE','ALL')")
    public TarifBase fixerBase(@PathVariable String type, @RequestBody @Valid TarifReq req) {
        return tarifService.fixerBase(type, req.prixBase(), req.devise());
    }

    @PostMapping("/api/media/resolve-prix")
    @PreAuthorize("hasAnyAuthority('TARIF_WRITE','ALL')")
    public Map<String, Object> resolvePrixAll() {
        int n = priceResolver.resolveTout();
        return Map.of("medias", n);
    }
}