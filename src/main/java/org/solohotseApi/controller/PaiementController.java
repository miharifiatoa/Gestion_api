package org.solohotseApi.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Commande;
import org.solohotseApi.entity.Paiement;
import org.solohotseApi.security.CurrentActeur;
import org.solohotseApi.security.Roles;
import org.solohotseApi.service.PaiementService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PaiementController {

    private final PaiementService service;

    @Value("${pripeo.api-key:}") private String apiKey;
    @Value("${pripeo.paypal-enabled:false}") private boolean paypal;
    @Value("${pripeo.stripe-publishable-key:}") private String stripePk;
    @Value("${pripeo.stripe-account:}") private String stripeAccount;

    // ── DTO (formes attendues par le front : paiementService.ts) ─────────

    public record FournisseurDto(String code, String libelle, boolean actif) {}

    public record InitReq(@NotNull Paiement.Fournisseur fournisseur) {}

    public record InitRes(Long idPaiement, String mode, String clientSecret, String publishableKey,
                          String stripeAccount, String urlPaiement, BigDecimal montant, String devise) {}

    public record StatutRes(String statut, String commandeStatut) {}

    public record PaiementAdminDto(Long idPaiement, Long idCommande, String referenceCommande, String fournisseur,
                                   String statut, BigDecimal montant, String devise, String refExterne,
                                   String acheteur, String erreur, LocalDateTime creeLe) {}

    // ── Moyens de paiement disponibles ───────────────────────────────────

    @GetMapping("/paiements/fournisseurs")
    public List<FournisseurDto> fournisseurs() {
        boolean pret = apiKey != null && !apiKey.isBlank();
        return List.of(
                new FournisseurDto("CARTE", "Carte bancaire", pret && !stripePk.isBlank()),
                new FournisseurDto("PAYPAL", "PayPal", pret && paypal));
    }

    // ── Initiation ───────────────────────────────────────────────────────

    @PostMapping("/commandes/{id}/paiements")
    public InitRes initier(@PathVariable Long id, @RequestBody @Valid InitReq req,
                           @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        if (key == null || key.length() < 8 || key.length() > 64)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "En-tete Idempotency-Key requis (8 a 64 caracteres)");
        return vue(service.initier(id, req.fournisseur(), key, CurrentActeur.requireId()));
    }

    // ── Suivi : le serveur interroge PRIPEO ──────────────────────────────

    @PostMapping("/paiements/{id}/verifier")
    public StatutRes verifier(@PathVariable Long id) {
        Paiement p = service.verifier(id, CurrentActeur.requireId(), Roles.isStaff());
        return new StatutRes(p.getStatut().name(), service.statutCommande(p.getIdCommande()));
    }

    @PostMapping("/paiements/{id}/capturer")
    public StatutRes capturer(@PathVariable Long id) {
        Paiement p = service.capturer(id, CurrentActeur.requireId());
        return new StatutRes(p.getStatut().name(), service.statutCommande(p.getIdCommande()));
    }

    // ── Administration ───────────────────────────────────────────────────

    @PostMapping("/paiements/{id}/rembourser")
    @PreAuthorize("hasAnyAuthority('PAIEMENT_WRITE','ALL')")
    public ResponseEntity<Void> rembourser(@PathVariable Long id, @RequestParam(required = false) String raison) {
        service.rembourser(id, raison);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/paiements")
    @PreAuthorize("hasAnyAuthority('PAIEMENT_WRITE','ALL')")
    public Page<PaiementAdminDto> liste(@RequestParam(required = false) String statut,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "25") int size) {
        Paiement.Statut st = null;
        if (statut != null && !statut.isBlank()) {
            try { st = Paiement.Statut.valueOf(statut.trim().toUpperCase()); }
            catch (IllegalArgumentException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Statut inconnu"); }
        }
        Page<Paiement> res = service.liste(st,
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100), Sort.by("creeLe").descending()));
        Map<Long, Commande> cmds = service.commandesDe(
                        res.getContent().stream().map(Paiement::getIdCommande).distinct().toList())
                .stream().collect(Collectors.toMap(Commande::getIdCommande, Function.identity()));

        return res.map(p -> {
            Commande c = cmds.get(p.getIdCommande());
            return new PaiementAdminDto(p.getIdPaiement(), p.getIdCommande(),
                    c != null ? c.getReference() : null, p.getFournisseur().name(), p.getStatut().name(),
                    p.getMontant(), p.getDevise(), p.getRefExterne(),
                    c != null ? c.getNomActeurSnapshot() : null, p.getErreur(), p.getCreeLe());
        });
    }

    // ── Mapping ──────────────────────────────────────────────────────────

    private InitRes vue(Paiement p) {
        boolean carte = p.getFournisseur() == Paiement.Fournisseur.CARTE;
        return new InitRes(p.getIdPaiement(),
                carte ? "STRIPE" : "REDIRECT",
                carte ? p.getSecretClient() : null,
                carte ? stripePk : null,
                carte && !stripeAccount.isBlank() ? stripeAccount : null,
                carte ? null : p.getUrlApprobation(),
                p.getMontant(), p.getDevise());
    }
}