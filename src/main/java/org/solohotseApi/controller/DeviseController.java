package org.solohotseApi.controller;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Devise;
import org.solohotseApi.repository.DeviseRepository;
import org.solohotseApi.service.DeviseService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/devises")
@RequiredArgsConstructor
public class DeviseController {

    private final DeviseRepository deviseRepo;
    private final DeviseService deviseService;

    /** Public : liste des devises actives. */
    @GetMapping
    public List<Devise> list() {
        return deviseRepo.findByActifTrueOrderByOrdreAsc();
    }

    /** Public : taux d'une devise. */
    @GetMapping("/{code}/taux")
    public Map<String, Object> taux(@PathVariable String code) {
        return deviseService.taux(code);
    }

    /** Public : conversion d'un montant. */
    @GetMapping("/convert")
    public Map<String, Object> convert(
            @RequestParam BigDecimal montant,
            @RequestParam String from,
            @RequestParam String to) {
        return deviseService.convertir(montant, from, to);
    }

    /** Admin : force le rafraîchissement des taux. */
    @PostMapping("/refresh")
    @PreAuthorize("hasAnyAuthority('TARIF_WRITE','ALL')")
    public Map<String, Object> refresh() {
        int n = deviseService.refreshRates();
        return Map.of("devises", n);
    }
}