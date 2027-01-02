package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Activite;
import org.solohotseApi.entity.Programme;
import org.solohotseApi.repository.*;
import org.solohotseApi.security.ScopeService;
import org.solohotseApi.service.ActiviteService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

import jakarta.persistence.EntityNotFoundException;
import org.solohotseApi.entity.Groupement;
import org.solohotseApi.repository.GroupementRepository;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Activite", description = "Gestion des Activite")
public class ActiviteController {

    private final ProgrammeRepository programmeRepository;
    private final ActiviteRepository activiteRepository;
    private final ActiviteService service;
    private final GroupementRepository groupementRepository;
    private final AttributDefinitionRepository attributDefinitionRepository;
    private final ScopeService scope;


    @PostMapping("/programmes/{idProgramme}/activites")
    @Operation(summary = "Créer une Activite (au moins un groupement)")
    @Transactional
    public ResponseEntity<?> addActivite(@PathVariable Long idProgramme, @RequestBody Activite body) {
        scope.requireProgramme(idProgramme);
        Programme programme = programmeRepository.findById(idProgramme)
                .orElseThrow(() -> new EntityNotFoundException("Programme non trouvé id: " + idProgramme));

        if (body.getNomActivite() == null || body.getNomActivite().isBlank()) {
            return bad("nomActivite est obligatoire");
        }
        Set<Groupement> groupements = resolveGroupements(body.getGroupements());
        if (groupements.isEmpty()) return bad("Au moins un groupement est obligatoire");

        // On recopie champ par champ : id, attributs et autres champs du corps sont ignorés
        Activite a = new Activite();
        a.setNomActivite(body.getNomActivite().trim());
        a.setTypeActivite(body.getTypeActivite());
        a.setObjectifActivite(body.getObjectifActivite());
        a.setProgramme(programme);
        a.setGroupements(groupements);

        return ResponseEntity.status(HttpStatus.CREATED).body(activiteRepository.save(a));
    }

    @PutMapping("/activites/{id}")
    @Operation(summary = "Modifier une Activite (et ses groupements)")
    @Transactional
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody Activite body) {
        scope.requireActivite(id);
        Activite a = activiteRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Activite non trouvée id: " + id));

        if (body.getNomActivite() == null || body.getNomActivite().isBlank()) {
            return bad("nomActivite est obligatoire");
        }
        a.setNomActivite(body.getNomActivite().trim());
        a.setTypeActivite(body.getTypeActivite());
        a.setObjectifActivite(body.getObjectifActivite());

        // Liste vide ou absente = groupements inchangés (au moins un est de toute façon obligatoire)
        if (body.getGroupements() != null && !body.getGroupements().isEmpty()) {
            Set<Groupement> groupements = resolveGroupements(body.getGroupements());
            a.getGroupements().clear();
            a.getGroupements().addAll(groupements);
        }
        return ResponseEntity.ok(activiteRepository.save(a));
    }

    private Set<Groupement> resolveGroupements(Collection<Groupement> sent) {
        if (sent == null) return new HashSet<>();
        Set<Long> ids = sent.stream()
                .filter(Objects::nonNull)
                .map(Groupement::getIdGroupement)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) return new HashSet<>();
        List<Groupement> found = groupementRepository.findAllById(ids);
        if (found.size() != ids.size()) throw new EntityNotFoundException("Un ou plusieurs groupements sont introuvables");
        // Phase 4 : chaque groupement rattaché doit être dans le périmètre de
        // l'appelant (403 sinon) — vaut pour la création et la modification.
        found.forEach(g -> scope.requireGroupement(g.getIdGroupement()));
        return new HashSet<>(found);
    }

    /** F-09 : rattacher des groupements à une activité (union, sans doublon). */
    @PostMapping("/activites/{id}/groupements")
    @Operation(summary = "Rattacher des groupements à une activité")
    // Phase 4 : permission d'écriture explicite (la règle URL STAFF_ONLY seule
    // laissait passer tout staff en lecture).
    @PreAuthorize("hasAnyAuthority('ACTIVITE_WRITE','ALL')")
    public ResponseEntity<?> ajouterGroupements(@PathVariable Long id,
                                                @RequestBody Map<String, List<Long>> body) {
        scope.requireActivite(id);
        Activite a = activiteRepository.findById(id).orElse(null);
        if (a == null) return ResponseEntity.status(404)
                .body(Map.of("message", "Activité introuvable"));
        List<Long> ids = body.get("groupements");
        if (ids == null || ids.isEmpty() || ids.stream().anyMatch(java.util.Objects::isNull)) {
            return bad("Au moins un groupement est obligatoire");
        }
        try {
            List<Groupement> trouves = groupementRepository.findAllById(ids);
            if (trouves.size() != ids.size()) {
                throw new jakarta.persistence.EntityNotFoundException("Un ou plusieurs groupements sont introuvables");
            }
            // Phase 4 : contrôle du périmètre de CHAQUE groupement ajouté (403 sinon).
            trouves.forEach(g -> scope.requireGroupement(g.getIdGroupement()));
            a.getGroupements().addAll(trouves);
            activiteRepository.save(a);
        } catch (jakarta.persistence.EntityNotFoundException e) {
            return bad(e.getMessage());
        }
        return ResponseEntity.ok(Map.of("groupements",
                a.getGroupements().stream().map(Groupement::getIdGroupement).sorted().toList()));
    }

    private static ResponseEntity<?> bad(String message) {
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }

    @GetMapping("/activites/{id}")
    @Operation(summary = "Obtenir un Activite par ID")
    public ResponseEntity<Activite> getById(@PathVariable Long id) {
        scope.requireActivite(id);
        return ResponseEntity.ok(service.getById(id));
    }


    @DeleteMapping("/activites/{id}")
    @Operation(summary = "Supprimer un Activite")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        scope.requireActivite(id);
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/activites")
    @Transactional(readOnly = true)
    public ResponseEntity<List<Activite>> getAll() {
        List<Activite> list = scope.activites(activiteRepository.findAllWithGroupements());
        if (!list.isEmpty()) {
            activiteRepository.fetchAttributs(list);
            attributDefinitionRepository.fetchValeurs(list);
        }
        return ResponseEntity.ok(list);
    }
}