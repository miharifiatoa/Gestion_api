package org.solohotseApi.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.NiveauLocalisation;
import org.solohotseApi.repository.NiveauLocalisationRepository;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/niveau-localisations")
@RequiredArgsConstructor
@Tag(name = "NiveauLocalisation")
public class NiveauLocalisationController {

    private final NiveauLocalisationRepository repository;

    @GetMapping
    public List<NiveauLocalisation> getAll() {
        return repository.findAllWithParent();
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody NiveauLocalisation niveau) {
        // --- FONCTION DE VÉRIFICATION ---
        if (niveau.getOrdre() == null || niveau.getOrdre() < 1) {
            return ResponseEntity.badRequest().body("L'ordre est obligatoire et doit être >= 1");
        }

        // Ordre 1 = racine, ne doit PAS avoir de parent
        if (niveau.getOrdre() == 1) {
            if (niveau.getNiveauParent() != null && niveau.getNiveauParent().getIdNiveau() != null) {
                return ResponseEntity.badRequest().body("Un niveau d'ordre 1 ne peut pas avoir de parent");
            }
            niveau.setNiveauParent(null);
        }
        // Ordre > 1 = DOIT avoir un parent
        else {
            if (niveau.getNiveauParent() == null || niveau.getNiveauParent().getIdNiveau() == null) {
                return ResponseEntity.badRequest().body("Un niveau d'ordre " + niveau.getOrdre() + " doit avoir un parent (niveauParent.idNiveau obligatoire)");
            }

            Long parentId = niveau.getNiveauParent().getIdNiveau();
            NiveauLocalisation parent = repository.findByIdWithParent(parentId)
                    .orElseThrow(() -> new RuntimeException("Parent non trouvé id=" + parentId));

            // Vérification hiérarchique : le parent doit avoir ordre = ordre actuel - 1
            if (parent.getOrdre() != niveau.getOrdre() - 1) {
                return ResponseEntity.badRequest().body(
                        "Incohérence hiérarchique : parent ordre=" + parent.getOrdre() +
                                " mais enfant ordre=" + niveau.getOrdre() + ". Le parent doit avoir ordre " + (niveau.getOrdre()-1)
                );
            }

            // Éviter boucle infinie (parent = soi-même)
            if (parent.getIdNiveau().equals(niveau.getIdNiveau())) {
                return ResponseEntity.badRequest().body("Un niveau ne peut pas être son propre parent");
            }

            niveau.setNiveauParent(parent);
        }

        niveau.setIdNiveau(null); // on ignore l'id envoyé par le client
        NiveauLocalisation saved = repository.save(niveau);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }
}