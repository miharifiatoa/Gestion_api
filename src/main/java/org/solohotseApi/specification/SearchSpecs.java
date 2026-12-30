package org.solohotseApi.specification;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import org.solohotseApi.entity.*;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import jakarta.persistence.criteria.Predicate;

public class SearchSpecs {

    public static Specification<Programme> programme(String nom, String collab, String desc) {
        return Specification.<Programme>where(AppSpecifications.<Programme>like("nomProgramme", nom))
                .and(AppSpecifications.<Programme>like("collaborateur", collab))
                .and(AppSpecifications.<Programme>like("description", desc));
    }

    public static Specification<Activite> activite(String nom, String type, String prog) {
        return Specification.<Activite>where(AppSpecifications.<Activite>like("nomActivite", nom))
                .and(AppSpecifications.<Activite>like("typeActivite", type))
                .and(AppSpecifications.<Activite>likeJoin("programme", "nomProgramme", prog));
    }

    public static Specification<AttributDefinition> attribut(String nom, String type, String activite) {
        return Specification.<AttributDefinition>where(AppSpecifications.<AttributDefinition>like("nomAttribut", nom))
                .and(AppSpecifications.<AttributDefinition>like("typeDonnee", type))
                .and(AppSpecifications.<AttributDefinition>likeJoin("activite", "nomActivite", activite));
    }

    public static Specification<ValeurAttribut> valeur(String valeur, String attribut) {
        return Specification.<ValeurAttribut>where(AppSpecifications.<ValeurAttribut>like("valeur", valeur))
                .and(AppSpecifications.<ValeurAttribut>likeJoin("attribut", "nomAttribut", attribut));
    }

    public static Specification<NiveauLocalisation> niveau(String nom) {
        return AppSpecifications.<NiveauLocalisation>like("nomNiveau", nom);
    }

    public static Specification<Localisation> localisation(String nom, String niveau) {
        return Specification.<Localisation>where(AppSpecifications.<Localisation>like("nomLocalisation", nom))
                .and(AppSpecifications.<Localisation>likeJoin("niveau", "nomNiveau", niveau));
    }

    public static Specification<Groupement> groupement(String nom, String loc) {
        return Specification.<Groupement>where(AppSpecifications.<Groupement>like("nomGroupement", nom))
                .and(AppSpecifications.<Groupement>likeJoin("localisation", "nomLocalisation", loc));
    }

    public static Specification<Beneficiaire> beneficiaire(String code, String groupement, String localisation) {
        return Specification.<Beneficiaire>where(AppSpecifications.<Beneficiaire>like("codeIdentificationBeneficiaire", code))
                .and(AppSpecifications.<Beneficiaire>likeJoin("groupement", "nomGroupement", groupement))
                .and(AppSpecifications.<Beneficiaire>likeDoubleJoin("groupement", "localisation", "nomLocalisation", localisation));
    }


    /** Restreint à un ensemble d'IDs ; global = pas de restriction ; ensemble vide = aucun résultat. */
    public static <T> Specification<T> scoped(boolean global, Collection<Long> ids, String... path) {
        return (root, query, cb) -> {
            if (global) return cb.conjunction();
            if (ids.isEmpty()) return cb.disjunction();
            Path<Long> p = root.get(path[0]);
            for (int i = 1; i < path.length; i++) p = p.get(path[i]);
            return p.in(ids);
        };
    }

    /**
     * Contrainte de sécurité pour la recherche publique de médias :
     * seuls les médias {@code PRET} et non supprimés sont visibles par les
     * non-staff (anonyme / client).
     */
    public static Specification<Media> pretOnly() {
        return (root, query, cb) -> cb.and(
                cb.equal(root.get("statut"), Media.MediaStatut.PRET),
                cb.isNull(root.get("supprimeLe"))
        );
    }


    public static Specification<Media> media(
            String q,            // recherche plein texte (titre + texteExtrait)
            String titre,
            String auteur,
            String typeMedia,
            String statut,
            Long idEntite,       // programme, activité, groupement, etc.
            String typeEntite    // "programme" | "activite" | "groupement" | ...
    ) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();

            // Toujours exclure les médias supprimés logiquement
            ps.add(cb.isNull(root.get("supprimeLe")));

            if (titre != null && !titre.isBlank()) {
                ps.add(cb.like(cb.lower(root.get("titre")), "%" + titre.toLowerCase() + "%"));
            }
            if (auteur != null && !auteur.isBlank()) {
                ps.add(cb.like(cb.lower(root.get("auteur")), "%" + auteur.toLowerCase() + "%"));
            }
            if (typeMedia != null && !typeMedia.isBlank()) {
                ps.add(cb.equal(root.get("typeMedia"), typeMedia));
            }
            if (statut != null && !statut.isBlank()) {
                ps.add(cb.equal(root.get("statut"), statut));
            }

            // Recherche plein texte (titre + texte extrait)
            if (q != null && !q.isBlank()) {
                String like = "%" + q.toLowerCase() + "%";
                ps.add(cb.or(
                        cb.like(cb.lower(root.get("titre")), like),
                        cb.like(cb.lower(root.get("texteExtrait")), like)
                ));
            }

            // Filtre par entité liée (many-to-many via media_lien)
            if (idEntite != null && typeEntite != null) {
                // Join sur les liens ; le nom du champ selon le type
                var liens = root.join("liens", JoinType.INNER);
                String champ = switch (typeEntite) {
                    case "programme"     -> "idProgramme";
                    case "activite"      -> "idActivite";
                    case "attribut"      -> "idAttribut";
                    case "valeur"        -> "idValeur";
                    case "beneficiaire"  -> "idBeneficiaire";
                    case "groupement"    -> "idGroupement";
                    case "localisation"  -> "idLocalisation";
                    default -> throw new IllegalArgumentException("typeEntite inconnu : " + typeEntite);
                };
                ps.add(cb.equal(liens.get(champ), idEntite));
                query.distinct(true);
            }

            return cb.and(ps.toArray(new Predicate[0]));
        };
    }
}