package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Beneficiaire;
import org.solohotseApi.entity.Groupement;
import org.solohotseApi.repository.BeneficiaireRepository;
import org.solohotseApi.repository.GroupementRepository;
import org.solohotseApi.security.ScopeService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

import jakarta.persistence.EntityNotFoundException;
import org.solohotseApi.entity.Personne;
import org.solohotseApi.repository.PersonneRepository;
import org.springframework.transaction.annotation.Transactional;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Beneficiaire", description = "Gestion des Beneficiaire")
public class BeneficiaireController {

    private final BeneficiaireRepository beneficiaireRepository;
    private final GroupementRepository groupementRepository;
    private final ScopeService scope;
    private final PersonneRepository personneRepository;


    @GetMapping("/beneficiaires")
    @Operation(summary = "Lister tous les Beneficiaire")
    public ResponseEntity<List<Beneficiaire>> getAll() {
        return ResponseEntity.ok(scope.beneficiaires(beneficiaireRepository.findAllWithGroupement()));
    }

    @GetMapping("/beneficiaires/{id}")
    @Operation(summary = "Obtenir un Beneficiaire par ID")
    public ResponseEntity<Beneficiaire> getById(@PathVariable Long id) {
        scope.requireBeneficiaire(id);
        Beneficiaire b = beneficiaireRepository.findByIdWithGroupement(id)
                .orElseThrow(() -> new RuntimeException("Beneficiaire non trouvé id: " + id));
        return ResponseEntity.ok(b);
    }

    @PostMapping("/groupements/{idGroupement}/beneficiaires")
    @Operation(summary = "Créer un Beneficiaire avec sa Personne (un seul appel)")
    @Transactional
    public ResponseEntity<?> create(@PathVariable Long idGroupement, @RequestBody Beneficiaire entity) {
        scope.requireGroupement(idGroupement);
        String code = trimToNull(entity.getCodeIdentificationBeneficiaire());
        if (code == null) return bad("codeIdentificationBeneficiaire est obligatoire");
        if (beneficiaireRepository.existsByCodeIdentificationBeneficiaire(code)) {
            return conflict("Ce code existe déjà : " + code);
        }

        Personne sent = entity.getPersonne();
        if (sent == null) return bad("Les informations de la personne (personne) sont obligatoires");

        Groupement groupement = groupementRepository.findById(idGroupement)
                .orElseThrow(() -> new EntityNotFoundException("Groupement non trouvé id: " + idGroupement));

        Personne personne;
        if (sent.getIdPersonne() != null) {
            // Personne déjà existante : on la réutilise au lieu de créer un doublon
            personne = personneRepository.findById(sent.getIdPersonne())
                    .orElseThrow(() -> new EntityNotFoundException("Personne non trouvée id: " + sent.getIdPersonne()));
            if (beneficiaireRepository.existsByPersonneIdPersonne(personne.getIdPersonne())) {
                return conflict("Cette personne est déjà bénéficiaire");
            }
        } else {
            String nom = trimToNull(sent.getNomComplet());
            if (nom == null) return bad("personne.nomComplet est obligatoire");

            String cin = trimToNull(sent.getCin());
            String email = trimToNull(sent.getEmail());
            if (cin != null && personneRepository.existsByCin(cin)) {
                return conflict("Une personne avec ce CIN existe déjà : " + cin);
            }
            if (email != null && personneRepository.existsByEmail(email)) {
                return conflict("Une personne avec cet e-mail existe déjà : " + email);
            }

            // On construit la personne champ par champ : rien d'autre du corps n'est retenu
            personne = new Personne();
            personne.setNomComplet(nom);
            personne.setCin(cin);
            personne.setEmail(email);
            personne.setTelephone(trimToNull(sent.getTelephone()));
        }

        entity.setIdBeneficiaire(null);
        entity.setCodeIdentificationBeneficiaire(code);
        entity.setGroupement(groupement);
        entity.setPersonne(personne); // enregistrée par cascade, dans la même transaction

        return ResponseEntity.status(HttpStatus.CREATED).body(beneficiaireRepository.save(entity));
    }

    @PostMapping("/groupements/{idGroupement}/beneficiaires/lot")
    @Operation(summary = "Importer plusieurs Beneficiaires (avec leur Personne) dans un groupement")
    @Transactional
    public ResponseEntity<?> createBatch(@PathVariable Long idGroupement, @RequestBody List<Beneficiaire> items) {
        scope.requireGroupement(idGroupement);
        Groupement groupement = groupementRepository.findById(idGroupement)
                .orElseThrow(() -> new EntityNotFoundException("Groupement non trouvé id: " + idGroupement));

        List<Beneficiaire> toSave = new ArrayList<>();
        List<Map<String, Object>> rejected = new ArrayList<>();
        Set<String> seenCodes = new HashSet<>();
        Set<String> seenCins = new HashSet<>();

        for (int i = 0; i < items.size(); i++) {
            Beneficiaire b = items.get(i);
            Personne sent = b == null ? null : b.getPersonne();
            String code = b == null ? null : trimToNull(b.getCodeIdentificationBeneficiaire());
            String nom = sent == null ? null : trimToNull(sent.getNomComplet());
            String cin = sent == null ? null : trimToNull(sent.getCin());
            String email = sent == null ? null : trimToNull(sent.getEmail());

            String error = null;
            if (code == null) error = "codeIdentificationBeneficiaire obligatoire";
            else if (nom == null) error = "personne.nomComplet obligatoire";
            else if (!seenCodes.add(code) || beneficiaireRepository.existsByCodeIdentificationBeneficiaire(code))
                error = "code déjà utilisé : " + code;
            else if (cin != null && (!seenCins.add(cin) || personneRepository.existsByCin(cin)))
                error = "CIN déjà utilisé : " + cin;
            else if (email != null && personneRepository.existsByEmail(email))
                error = "e-mail déjà utilisé : " + email;

            if (error != null) {
                rejected.add(Map.of("ligne", i + 1, "raison", error));
                continue;
            }

            Personne p = new Personne();
            p.setNomComplet(nom);
            p.setCin(cin);
            p.setEmail(email);
            p.setTelephone(trimToNull(sent.getTelephone()));

            Beneficiaire nb = new Beneficiaire();
            nb.setCodeIdentificationBeneficiaire(code);
            nb.setGroupement(groupement);
            nb.setPersonne(p);
            toSave.add(nb);
        }

        beneficiaireRepository.saveAll(toSave);
        return ResponseEntity.ok(Map.of("crees", toSave.size(), "rejetes", rejected));
    }

    @PutMapping("/beneficiaires/{id}")
    @Operation(summary = "Modifier un Beneficiaire et sa Personne")
    @Transactional
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody Beneficiaire entity) {
        scope.requireBeneficiaire(id);
        Beneficiaire existing = beneficiaireRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Beneficiaire non trouvé id: " + id));

        String code = trimToNull(entity.getCodeIdentificationBeneficiaire());
        if (code == null) return bad("codeIdentificationBeneficiaire est obligatoire");
        if (!existing.getCodeIdentificationBeneficiaire().equals(code)
                && beneficiaireRepository.existsByCodeIdentificationBeneficiaire(code)) {
            return conflict("Ce code existe déjà : " + code);
        }
        existing.setCodeIdentificationBeneficiaire(code);

        Personne sent = entity.getPersonne();
        if (sent != null) {
            Personne p = existing.getPersonne();
            String nom = trimToNull(sent.getNomComplet());
            if (nom == null) return bad("personne.nomComplet est obligatoire");

            String cin = trimToNull(sent.getCin());
            String email = trimToNull(sent.getEmail());
            if (cin != null && personneRepository.existsByCinAndIdPersonneNot(cin, p.getIdPersonne())) {
                return conflict("Une autre personne a déjà ce CIN : " + cin);
            }
            if (email != null && personneRepository.existsByEmailAndIdPersonneNot(email, p.getIdPersonne())) {
                return conflict("Une autre personne a déjà cet e-mail : " + email);
            }

            p.setNomComplet(nom);
            p.setCin(cin);
            p.setEmail(email);
            p.setTelephone(trimToNull(sent.getTelephone()));
        }

        return ResponseEntity.ok(beneficiaireRepository.save(existing));
    }

    private static String trimToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    static ResponseEntity<?> bad(String message) {
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }

    private static ResponseEntity<?> conflict(String message) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", message));
    }

    @DeleteMapping("/beneficiaires/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        scope.requireBeneficiaire(id);
        beneficiaireRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}