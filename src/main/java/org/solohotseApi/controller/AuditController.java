package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.JournalAudit;
import org.solohotseApi.entity.RoleActeur.Permission;
import org.solohotseApi.repository.ActeurRepository;
import org.solohotseApi.repository.JournalAuditRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Lecture seule : aucun POST/PUT/DELETE, le journal ne se modifie pas via l'API. */
@RestController
@RequestMapping("/api/journal-audit")
@RequiredArgsConstructor
@Tag(name = "Audit", description = "Consultation du journal d'audit (permission AUDIT_READ)")
public class AuditController {

    private final JournalAuditRepository repository;
    private final ActeurRepository acteurRepository;

    @Operation(summary = "Rechercher dans le journal (filtres optionnels, paginé, plus récent d'abord)")
    @GetMapping
    public ResponseEntity<?> rechercher(
            @AuthenticationPrincipal Long idActeur,
            @RequestParam(required = false) String acteur,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String entite,
            @RequestParam(required = false) Long idEntite,
            @RequestParam(required = false) Boolean succes,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime du,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime au,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {

        if (!autorise(idActeur)) return refus();

        Specification<JournalAudit> spec = (root, q, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (notBlank(acteur)) p.add(cb.equal(root.get("acteur"), acteur));
            if (notBlank(action)) p.add(cb.equal(root.get("action"), action.toUpperCase()));
            if (notBlank(entite)) p.add(cb.equal(root.get("entite"), entite.toUpperCase()));
            if (idEntite != null) p.add(cb.equal(root.get("idEntite"), idEntite));
            if (succes != null)   p.add(cb.equal(root.get("succes"), succes));
            if (du != null)       p.add(cb.greaterThanOrEqualTo(root.get("creeLe"), du));
            if (au != null)       p.add(cb.lessThanOrEqualTo(root.get("creeLe"), au));
            return cb.and(p.toArray(new Predicate[0]));
        };
        return ResponseEntity.ok(repository.findAll(spec,
                PageRequest.of(page, Math.min(size, 200), Sort.by(Sort.Direction.DESC, "creeLe"))));
    }

    @Operation(summary = "Historique complet d'une entité (ex : /api/journal-audit/entite/COMMANDE/12)")
    @GetMapping("/entite/{entite}/{id}")
    public ResponseEntity<?> historique(@AuthenticationPrincipal Long idActeur,
                                        @PathVariable String entite, @PathVariable Long id) {
        if (!autorise(idActeur)) return refus();
        Specification<JournalAudit> spec = (root, q, cb) -> cb.and(
                cb.equal(root.get("entite"), entite.toUpperCase()),
                cb.equal(root.get("idEntite"), id));
        return ResponseEntity.ok(repository.findAll(spec, Sort.by(Sort.Direction.DESC, "creeLe")));
    }

    private boolean autorise(Long idActeur) {
        return idActeur != null && acteurRepository.findById(idActeur)
                .map(a -> a.getRole().hasPermission(Permission.AUDIT_READ)).orElse(false);
    }
    private ResponseEntity<?> refus() {
        return ResponseEntity.status(403).body(Map.of("message", "Permission AUDIT_READ requise"));
    }
    private static boolean notBlank(String s) { return s != null && !s.isBlank(); }
}
