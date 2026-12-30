package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.*;
import org.solohotseApi.repository.*;
import org.solohotseApi.security.ScopeService;
import org.solohotseApi.service.ValeurAttributService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.solohotseApi.controller.BeneficiaireController.bad;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "ValeurAttribut", description = "Gestion des ValeurAttribut")
public class ValeurAttributController {

    private final ValeurAttributService service;
    private final ValeurAttributRepository valeurAttributRepository;
    private final AttributDefinitionRepository attributDefinitionRepository;
    private final ScopeService scope;
    private final GroupementRepository groupementRepository;
    private final LocalisationRepository localisationRepository;
    private final BeneficiaireRepository beneficiaireRepository;
    private final ActiviteRepository activiteRepository;

    @GetMapping("/valeur-attributs")
    @Operation(summary = "Lister tous les ValeurAttribut (avec leur attribut)")
    @Transactional(readOnly = true)
    public ResponseEntity<List<ValeurAttribut>> getAll() {
        return ResponseEntity.ok(scope.valeurs(valeurAttributRepository.findAllWithAttribut()));
    }

    @GetMapping("/valeur-attributs/{id}")
    @Operation(summary = "Obtenir un ValeurAttribut par ID")
    @Transactional(readOnly = true)
    public ResponseEntity<ValeurAttribut> getById(@PathVariable Long id) {
        ValeurAttribut v = valeurAttributRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("ValeurAttribut non trouvée id: " + id));
        scope.requireValeur(v);
        return ResponseEntity.ok(valeurAttributRepository.findByIdWithAttribut(id)
                .orElseThrow(() -> new EntityNotFoundException("ValeurAttribut non trouvée id: " + id)));
    }

    @GetMapping("/beneficiaires/{idBeneficiaire}/valeur-attributs")
    @Operation(summary = "Valeurs saisies pour un bénéficiaire")
    @Transactional(readOnly = true)
    public ResponseEntity<List<ValeurAttribut>> byBeneficiaire(@PathVariable Long idBeneficiaire) {
        scope.requireBeneficiaire(idBeneficiaire);
        if (!beneficiaireRepository.existsById(idBeneficiaire)) {
            throw new EntityNotFoundException("Beneficiaire non trouvé id: " + idBeneficiaire);
        }
        return ResponseEntity.ok(valeurAttributRepository.findByBeneficiaire(idBeneficiaire));
    }

    @GetMapping("/attribut-definitions/{idAttribut}/valeur-attributs")
    @Operation(summary = "Valeurs d'un attribut, avec leur bénéficiaire")
    @Transactional(readOnly = true)
    public ResponseEntity<List<ValeurAttribut>> byAttribut(@PathVariable Long idAttribut) {
        scope.requireAttribut(idAttribut);
        if (!attributDefinitionRepository.existsById(idAttribut)) {
            throw new EntityNotFoundException("AttributDefinition non trouvé id: " + idAttribut);
        }
        return ResponseEntity.ok(valeurAttributRepository.findByAttributWithBeneficiaire(idAttribut));
    }

    private static ResponseEntity<?> bad(String message) {
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }

    @PostMapping("/attribut-definitions/{idAttribut}/valeur-attributs")
    @Operation(summary = "Créer une valeur pour un attribut, avec un bénéficiaire (optionnel)")
    @Transactional
    public ResponseEntity<?> create(@PathVariable Long idAttribut, @RequestBody ValeurAttribut body) {
        AttributDefinition attribut = attributDefinitionRepository.findById(idAttribut)
                .orElseThrow(() -> new EntityNotFoundException("AttributDefinition non trouvé id: " + idAttribut));
        scope.requireAttribut(idAttribut);

        if (body.getValeur() == null || body.getValeur().isBlank()) return bad("valeur est obligatoire");

        final Long idAct = attribut.getActivite() != null ? attribut.getActivite().getIdActivite() : null;
        Long idB = body.getBeneficiaire() != null ? body.getBeneficiaire().getIdBeneficiaire() : null;
        Long idG = body.getGroupement() != null ? body.getGroupement().getIdGroupement() : null;
        Long idL = body.getLocalisation() != null ? body.getLocalisation().getIdLocalisation() : null;

        if ((idB != null ? 1 : 0) + (idG != null ? 1 : 0) + (idL != null ? 1 : 0) > 1) {
            return bad("Une seule cible à la fois : bénéficiaire, groupement ou zone");
        }

        AttributDefinition.Portee portee = attribut.getPortee() != null
                ? attribut.getPortee() : AttributDefinition.Portee.BENEFICIAIRE;
        switch (portee) {
            case ACTIVITE     -> { if (idB != null || idG != null || idL != null) return bad("Attribut commun à l'activité : aucune cible"); }
            case LOCALISATION -> { if (idL == null) return bad("Cet attribut se saisit par zone : localisation obligatoire"); }
            case GROUPEMENT   -> { if (idG == null) return bad("Cet attribut se saisit par groupement : groupement obligatoire"); }
            case BENEFICIAIRE -> { if (idG != null || idL != null) return bad("Cet attribut se saisit par bénéficiaire"); }
        }

        ValeurAttribut v = new ValeurAttribut();
        v.setValeur(body.getValeur().trim());
        v.setDateSaisie(LocalDateTime.now());   // heure du serveur, jamais celle du client : sert au déroulement par date
        v.setAttribut(attribut);
        v.setDescription(body.getDescription() != null && !body.getDescription().isBlank()
                ? body.getDescription().trim()
                : (portee == AttributDefinition.Portee.BENEFICIAIRE ? "partiel" : "commune"));

        if (idB != null) {
            scope.requireBeneficiaire(idB);
            Beneficiaire b = beneficiaireRepository.findById(idB)
                    .orElseThrow(() -> new EntityNotFoundException("Beneficiaire non trouvé id: " + idB));
            if (idAct != null && !activiteRepository.isGroupementDansActivite(idAct, b.getGroupement().getIdGroupement())) {
                return bad("Le groupement de ce bénéficiaire ne participe pas à l'activité de cet attribut");
            }
            v.setBeneficiaire(b);
        }
        if (idG != null) {
            scope.requireGroupement(idG);
            Groupement g = groupementRepository.findById(idG)
                    .orElseThrow(() -> new EntityNotFoundException("Groupement non trouvé id: " + idG));
            if (idAct != null && !activiteRepository.isGroupementDansActivite(idAct, idG)) {
                return bad("Ce groupement ne participe pas à l'activité de cet attribut");
            }
            v.setGroupement(g);
        }
        if (idL != null) {
            scope.requireLocalisation(idL);
            Localisation l = localisationRepository.findById(idL)
                    .orElseThrow(() -> new EntityNotFoundException("Localisation non trouvée id: " + idL));
            boolean dans = groupementRepository.findByLocalisationIdLocalisation(idL).stream()
                    .anyMatch(g -> idAct != null && activiteRepository.isGroupementDansActivite(idAct, g.getIdGroupement()));
            if (idAct != null && !dans) return bad("Cette zone ne contient aucun groupement de l'activité");
            v.setLocalisation(l);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(valeurAttributRepository.save(v));
    }

    @PutMapping("/valeur-attributs/{id}")
    @Transactional
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody ValeurAttribut body) {
        ValeurAttribut v = valeurAttributRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("ValeurAttribut non trouvée id: " + id));
        scope.requireValeur(v);
        if (body.getValeur() == null || body.getValeur().isBlank()) return bad("valeur est obligatoire");
        v.setValeur(body.getValeur().trim());

        if (body.getBeneficiaire() != null && body.getBeneficiaire().getIdBeneficiaire() != null) {
            scope.requireBeneficiaire(body.getBeneficiaire().getIdBeneficiaire());
            Beneficiaire b = beneficiaireRepository.findById(body.getBeneficiaire().getIdBeneficiaire())
                    .orElseThrow(() -> new EntityNotFoundException("Beneficiaire non trouvé"));
            Long idActivite = v.getAttribut().getActivite().getIdActivite();
            if (!activiteRepository.isGroupementDansActivite(idActivite, b.getGroupement().getIdGroupement())) {
                return bad("Le groupement de ce bénéficiaire ne participe pas à l'activité de cet attribut");
            }
            v.setBeneficiaire(b);
        }
        return ResponseEntity.ok(valeurAttributRepository.save(v));
    }

    @DeleteMapping("/valeur-attributs/{id}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        scope.requireValeur(valeurAttributRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("ValeurAttribut non trouvée id: " + id)));
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}