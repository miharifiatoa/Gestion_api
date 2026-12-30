package org.solohotseApi.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Commande;
import org.solohotseApi.entity.JournalAudit;
import org.solohotseApi.repository.JournalAuditRepository;
import org.solohotseApi.security.Roles;
import org.solohotseApi.service.CommandeService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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

    @PostMapping("/api/commandes")
    public Commande passer() {
        return commandeService.passer();
    }

    @GetMapping("/api/commandes")
    public List<Commande> mesCommandes() {
        return commandeService.mesCommandes();
    }

    @PostMapping("/api/commandes/{id}/paiement")
    @PreAuthorize("hasAnyAuthority('PAIEMENT_WRITE','ALL')")
    public Commande confirmer(@PathVariable Long id, @RequestBody @Valid PaiementReq r) {
        return commandeService.confirmerPaiement(id, r.reference());
    }

    @GetMapping("/api/audit")
    @PreAuthorize("hasAnyAuthority('AUDIT_READ','ALL')")
    public Page<JournalAudit> audit(
            @PageableDefault(size = 50, sort = "creeLe", direction = Sort.Direction.DESC)
            Pageable p) {
        return auditRepo.findAll(p);
    }
}