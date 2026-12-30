package org.solohotseApi.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Commande;
import org.solohotseApi.entity.JournalAudit;
import org.solohotseApi.repository.JournalAuditRepository;
import org.solohotseApi.security.Roles;
import org.solohotseApi.service.CommandeService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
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
    private final JournalAuditRepository auditRepo;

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

    @PostMapping("/api/commandes/{id}/paiement")
    @PreAuthorize("hasAnyAuthority('PAIEMENT_WRITE','ALL')")
    public ResponseEntity<?> confirmer(@PathVariable Long id, @RequestBody @Valid PaiementReq r) {
        try {
            return ResponseEntity.ok(commandeService.confirmerPaiement(id, r.reference()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/api/audit")
    @PreAuthorize("hasAnyAuthority('AUDIT_READ','ALL')")
    public Page<JournalAudit> audit(
            @PageableDefault(size = 50, sort = "creeLe", direction = Sort.Direction.DESC)
            Pageable p) {
        return auditRepo.findAll(p);
    }
}