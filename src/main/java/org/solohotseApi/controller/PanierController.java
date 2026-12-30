package org.solohotseApi.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.service.PanierService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/panier") @RequiredArgsConstructor
public class PanierController {
    private final PanierService panierService;
    public record AjoutReq(@NotNull Long idMedia, @NotBlank String licence) {}

    @GetMapping
    public PanierService.PanierDto get() { return panierService.get(); }
    @PostMapping("/lignes") public PanierService.PanierDto ajouter(@RequestBody @Valid AjoutReq r) {
        return panierService.ajouter(r.idMedia(), r.licence());
    }
    @DeleteMapping("/lignes/{idLigne}") public PanierService.PanierDto retirer(@PathVariable Long idLigne) {
        return panierService.retirer(idLigne);
    }
    @DeleteMapping public ResponseEntity<Void> vider() { panierService.vider(); return ResponseEntity.noContent().build(); }
}