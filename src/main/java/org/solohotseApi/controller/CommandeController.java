package org.solohotseApi.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Commande;
import org.solohotseApi.security.Roles;
import org.solohotseApi.service.CommandeService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class CommandeController {

    private final CommandeService commandeService;
    private final org.solohotseApi.i18n.Messages messages;

    public record PaiementReq(@NotBlank String reference) {}

    /**
     * Un staff peut lire n'importe quelle commande ; un CLIENT ne peut lire
     * que les siennes. On exige donc staff ET la permission COMMANDE_READ
     * (ou ALL). Un CLIENT avec COMMANDE_READ n'a plus d'accès global.
     */
    private static boolean lectureStaff(Authentication a) {
        return Roles.isStaff(a) && a.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(s -> s.equals("COMMANDE_READ") || s.equals("ALL"));
    }

    /**
     * Passage de commande. Les refus métier (panier vide, média non vendable,
     * consentement manquant, licence inactive…) renvoient un statut 4xx avec
     * {"message": …} — jamais un 500 générique.
     */
    @PostMapping("/api/commandes")
    public ResponseEntity<?> passer() {
        try {
            return ResponseEntity.ok(commandeService.passer());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/api/commandes")
    public List<Commande> mesCommandes() {
        return commandeService.mesCommandes();
    }

    /** F-03 : détail d'une commande — le propriétaire ou le staff (sinon 404 anti-énumération). */
    @GetMapping("/api/commandes/{id}")
    public ResponseEntity<?> detail(@PathVariable Long id, Authentication auth) {
        return commandeService.chercher(id, org.solohotseApi.security.CurrentActeur.requireId(), lectureStaff(auth))
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("message", messages.t("erreur.paiement.commande.introuvable"))));
    }

    @PostMapping("/api/commandes/{id}/paiement")
    @PreAuthorize("hasAnyAuthority('PAIEMENT_WRITE','ALL')")
    public ResponseEntity<?> confirmer(@PathVariable Long id, @RequestBody @Valid PaiementReq r) {
        try {
            return ResponseEntity.ok(commandeService.confirmerPaiement(id, r.reference()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

}