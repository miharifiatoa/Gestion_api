package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Commande;
import org.solohotseApi.entity.CommandeLigne;
import org.solohotseApi.entity.Media;
import org.solohotseApi.entity.Panier;
import org.solohotseApi.entity.PanierLigne;
import org.solohotseApi.event.PaiementEvents;
import org.solohotseApi.repository.CommandeLigneRepository;
import org.solohotseApi.repository.CommandeRepository;
import org.solohotseApi.repository.MediaRepository;
import org.solohotseApi.repository.PanierRepository;
import org.solohotseApi.security.SecurityUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CommandeService {

    private final PanierRepository panierRepo;
    private final CommandeRepository commandeRepo;
    private final CommandeLigneRepository ligneRepo;
    private final MediaRepository mediaRepo;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    @Transactional
    public Commande passer() {
        String acteur = SecurityUtils.requireUsername();   // = String.valueOf(idActeur), ex. "1"

        // PanierRepository a findByIdActeur(Long) — on convertit
        Long idActeur = Long.parseLong(acteur);
        Panier p = panierRepo.findByIdActeur(idActeur)
                .orElseThrow(() -> new IllegalStateException("Panier vide"));
        if (p.getLignes().isEmpty()) throw new IllegalStateException("Panier vide");

        BigDecimal total = BigDecimal.ZERO;
        String devise = "EUR";

        // Vérifier la disponibilité de chaque média
        for (PanierLigne l : p.getLignes()) {
            Media m = mediaRepo.findById(l.getIdMedia())
                    .orElseThrow(() -> new IllegalStateException(
                            "Média supprimé : " + l.getIdMedia()));
            if (m.getStatut() != Media.MediaStatut.PRET) {
                throw new IllegalStateException(
                        "Média non disponible : " + l.getIdMedia());
            }
            total = total.add(
                    l.getPrixUnitaire().multiply(BigDecimal.valueOf(l.getQuantite())));
            if (l.getDevise() != null) devise = l.getDevise();
        }

        Commande c = Commande.builder()
                .acteur(acteur)
                .idActeur(idActeur)
                .statut("EN_ATTENTE_PAIEMENT")
                .total(total)
                .devise(devise)
                .build();

        // Créer les lignes
        for (PanierLigne l : p.getLignes()) {
            String codeLicence = l.getLicence() != null && l.getLicence().getCode() != null
                    ? l.getLicence().getCode()
                    : "WEB";

            c.getLignes().add(CommandeLigne.builder()
                    .commande(c)
                    .idMedia(l.getIdMedia())
                    .prixApplique(l.getPrixUnitaire())
                    .devise(l.getDevise() != null ? l.getDevise() : devise)
                    .licence(codeLicence)
                    .build());
        }

        commandeRepo.save(c);

        // Vider le panier
        p.getLignes().clear();
        p.setModifieLe(LocalDateTime.now());
        panierRepo.save(p);

        audit.log("COMMANDE_CREEE", "COMMANDE", c.getIdCommande(),
                "total=" + total + " " + devise);
        return c;
    }

    @Transactional
    public Commande confirmerPaiement(Long idCommande, String reference) {
        Commande c = commandeRepo.findById(idCommande)
                .orElseThrow(() -> new IllegalArgumentException("Commande introuvable"));
        if ("PAYEE".equals(c.getStatut())) return c;   // idempotent
        c.setStatut("PAYEE");
        c.setPayeLe(LocalDateTime.now());
        c.setReferencePaiement(reference);
        commandeRepo.save(c);

        // ⬇️ Déclenche l'email de confirmation même pour un rapprochement manuel
        //    (virement confirmé à la main), au même titre qu'un paiement en ligne.
        events.publishEvent(new PaiementEvents.CommandePayee(c.getIdCommande()));

        audit.log("PAIEMENT_CONFIRME", "COMMANDE", idCommande, "ref=" + reference);
        return c;
    }

    @Transactional(readOnly = true)
    public List<Commande> mesCommandes() {
        String acteur = SecurityUtils.requireUsername();
        List<Commande> l = commandeRepo.findByActeurOrderByCreeLeDesc(acteur);
        l.forEach(c -> c.getLignes().size());
        return l;
    }

    @Transactional(readOnly = true)
    public boolean peutAccederOriginal(Long idMedia, String acteur) {
        return acteur != null && ligneRepo.aAchete(acteur, idMedia);
    }
}