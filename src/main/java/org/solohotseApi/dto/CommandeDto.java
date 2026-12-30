package org.solohotseApi.dto;

import org.solohotseApi.entity.Commande;
import org.solohotseApi.entity.CommandeLigne;
import org.solohotseApi.entity.Media;
import org.solohotseApi.entity.Paiement;
import org.solohotseApi.repository.MediaRepository;
import org.solohotseApi.repository.PaiementRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

public record CommandeDto(
        Long idCommande,
        String reference,
        String statut,
        Long idActeur,
        String nomActeur,                       // jointure (ou snapshot)
        BigDecimal montantTotal,
        String devise,
        LocalDateTime creeLe,
        LocalDateTime payeLe,                   // ⬅️ AJOUTÉ
        List<CommandeLigneDto> lignes,
        PaiementResume paiement                 // ⬅️ AJOUTÉ
) {

    public record CommandeLigneDto(
            Long idLigne,                       // ⬅️ AJOUTÉ
            Long idMedia,
            String titreSnapshot,
            Integer quantite,
            BigDecimal prixUnitaire,            // ⬅️ conservé
            String licence                      // ⬅️ AJOUTÉ
    ) {}

    public record PaiementResume(
            String fournisseur,
            String statut
    ) {}

    /* ═══════════════════════════ Mappers ═══════════════════════════ */

    /** Sans résolution de paiement (lignes + snapshot seulement). */
    public static CommandeDto from(Commande c, MediaRepository medias) {
        return from(c, medias, null);
    }

    /** Version complète : inclut le résumé du dernier paiement si fourni. */
    public static CommandeDto from(Commande c, MediaRepository medias, PaiementRepository paiements) {
        if (c == null) return null;

        List<CommandeLigneDto> lignes = c.getLignes() == null
                ? List.of()
                : c.getLignes().stream()
                .map(l -> ligneFrom(l, medias))
                .collect(Collectors.toList());

        PaiementResume payResume = null;
        if (paiements != null) {
            payResume = paiements
                    .findFirstByIdCommandeOrderByCreeLeDesc(c.getIdCommande())
                    .map(p -> new PaiementResume(
                            p.getFournisseur() != null ? p.getFournisseur().name() : null,
                            p.getStatut() != null ? p.getStatut().name() : null))
                    .orElse(null);
        }

        return new CommandeDto(
                c.getIdCommande(),
                c.getReference(),
                c.getStatut(),
                c.getIdActeur(),
                c.getNomActeurSnapshot() != null ? c.getNomActeurSnapshot() : c.getActeur(),
                c.getTotal(),
                c.getDevise(),
                c.getCreeLe(),
                c.getPayeLe(),
                lignes,
                payResume
        );
    }

    /** Mapping d'une ligne (fallback sur le titre du média si le snapshot est vide). */
    private static CommandeLigneDto ligneFrom(CommandeLigne l, MediaRepository medias) {
        String titre = l.getTitreSnapshot();
        if ((titre == null || titre.isBlank()) && medias != null) {
            titre = medias.findById(l.getIdMedia())
                    .map(Media::getTitre)
                    .orElse(null);
        }
        return new CommandeLigneDto(
                l.getIdLigne(),
                l.getIdMedia(),
                titre,
                1,                                          // média numérique : quantité 1
                l.getPrixApplique(),
                l.getLicence()
        );
    }
}