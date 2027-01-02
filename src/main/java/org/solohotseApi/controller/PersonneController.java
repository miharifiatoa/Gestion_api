package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.PersonneDto;
import org.solohotseApi.entity.Beneficiaire;
import org.solohotseApi.entity.Personne;
import org.solohotseApi.repository.BeneficiaireRepository;
import org.solohotseApi.security.Scope;
import org.solohotseApi.security.ScopeService;
import org.solohotseApi.service.PersonneService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/personnes")
@RequiredArgsConstructor
@Tag(name = "Personne", description = "Gestion des Personne")
public class PersonneController {

    private final PersonneService service;
    private final ScopeService scope;
    private final BeneficiaireRepository beneficiaireRepository;

    @GetMapping
    @Operation(summary = "Lister tous les Personne")
    @Transactional(readOnly = true)
    public ResponseEntity<List<PersonneDto>> getAll() {
        List<Personne> list = service.getAll();
        Scope s = scope.get();
        boolean masquer = !s.global();
        if (s.global()) return ResponseEntity.ok(list.stream().map(p -> PersonneDto.de(p, false)).toList());

        // Les personnes rattachées à un bénéficiaire hors périmètre sont masquées ;
        // les personnes sans bénéficiaire (acteurs) restent visibles au staff.
        Set<Long> ids = new HashSet<>();
        for (Personne p : list) ids.add(p.getIdPersonne());
        Set<Long> masquees = new HashSet<>();
        if (!ids.isEmpty()) {
            for (Object[] r : beneficiaireRepository.findPersonneIdBeneficiaireIdPairs(ids)) {
                Long idPersonne = (Long) r[0], idBeneficiaire = (Long) r[1];
                if (!s.beneficiaires().contains(idBeneficiaire)) masquees.add(idPersonne);
            }
        }
        return ResponseEntity.ok(list.stream()
                .filter(p -> !masquees.contains(p.getIdPersonne()))
                .map(p -> PersonneDto.de(p, masquer))
                .toList());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtenir un Personne par ID")
    public ResponseEntity<PersonneDto> getById(@PathVariable Long id) {
        Personne p = service.getById(id);
        requirePersonneVisible(p);
        return ResponseEntity.ok(PersonneDto.de(p, !scope.get().global()));
    }

    @PostMapping
    @Operation(summary = "Créer un Personne")
    public ResponseEntity<PersonneDto> create(@RequestBody Personne entity) {
        return ResponseEntity.ok(PersonneDto.de(service.create(entity), !scope.get().global()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier un Personne")
    public ResponseEntity<PersonneDto> update(@PathVariable Long id, @RequestBody Personne entity) {
        requirePersonneVisible(service.getById(id));
        return ResponseEntity.ok(PersonneDto.de(service.update(id, entity), !scope.get().global()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un Personne")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        requirePersonneVisible(service.getById(id));
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Garde-fou de périmètre : une personne rattachée à un bénéficiaire
     * hors du périmètre du staff est refusée (403).
     */
    private void requirePersonneVisible(Personne p) {
        Scope s = scope.get();
        if (s.global()) return;
        beneficiaireRepository.findByPersonne_IdPersonne(p.getIdPersonne())
                .filter(b -> !s.beneficiaires().contains(b.getIdBeneficiaire()))
                .ifPresent(b -> {
                    throw new AccessDeniedException(
                            "Personne hors de votre périmètre (id " + p.getIdPersonne() + ")");
                });
    }
}
