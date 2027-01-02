package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.audit.AuditTrailService;
import org.solohotseApi.entity.Commande;
import org.solohotseApi.entity.CommandeLigne;
import org.solohotseApi.entity.Panier;
import org.solohotseApi.entity.PanierLigne;
import org.solohotseApi.event.PaiementEvents;
import org.solohotseApi.repository.CommandeLigneRepository;
import org.solohotseApi.repository.CommandeRepository;
import org.solohotseApi.repository.PanierRepository;
import org.solohotseApi.security.SecurityUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CommandeService {

    private final PanierRepository panierRepo;
    private final CommandeRepository commandeRepo;
    private final CommandeLigneRepository ligneRepo;
    private final TarifService tarifService;
    private final AuditTrailService audit;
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

        // Revalidation tarifaire à la commande : le prix figé à l'ajout n'est PAS
        // une source de vérité. TarifService.calculer contrôle à nouveau :
        //   - la vendabilité du média (PRET, non supprimé, en vente)          [vente]
        //   - la licence (connue, active, coefficient valide)                 [licence]
        //   - le consentement (personne/mineur identifié => consentement ok)  [consentement]
        // et recalcule base × coefficient. Toute ligne non vendable échoue la commande.
        List<TarifService.Prix> prixRevalides = new ArrayList<>(p.getLignes().size());
        for (PanierLigne l : p.getLignes()) {
            String codeLicence = l.getLicence() != null && l.getLicence().getCode() != null
                    ? l.getLicence().getCode()
                    : "WEB";
            TarifService.Prix px = tarifService.calculer(l.getIdMedia(), codeLicence);
            prixRevalides.add(px);
            total = total.add(px.montant().multiply(BigDecimal.valueOf(l.getQuantite())));
        }
        if (!prixRevalides.isEmpty()) devise = prixRevalides.get(0).devise();

        Commande c = Commande.builder()
                .acteur(acteur)
                .idActeur(idActeur)
                .statut("EN_ATTENTE_PAIEMENT")
                .total(total)
                .devise(devise)
                .build();

        // Créer les lignes avec le prix revalidé
        for (int i = 0; i < p.getLignes().size(); i++) {
            PanierLigne l = p.getLignes().get(i);
            String codeLicence = l.getLicence() != null && l.getLicence().getCode() != null
                    ? l.getLicence().getCode()
                    : "WEB";

            c.getLignes().add(CommandeLigne.builder()
                    .commande(c)
                    .idMedia(l.getIdMedia())
                    .prixApplique(prixRevalides.get(i).montant())
                    .devise(prixRevalides.get(i).devise())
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

    /** F-03 : lecture d'une commande, scopée au propriétaire (le staff à COMMANDE_READ voit tout). */
    @Transactional(readOnly = true)
    public java.util.Optional<Commande> chercher(Long id, Long idActeur, boolean staff) {
        return commandeRepo.findById(id)
                .filter(c -> staff || java.util.Objects.equals(c.getIdActeur(), idActeur));
    }

    @Transactional(readOnly = true)
    public List<Commande> mesCommandes() {
        String acteur = SecurityUtils.requireUsername();
        // Join fetch des lignes : 1 requête (le forEach d'initialisation paresseuse
        // générait 1 requête par commande — N+1).
        return commandeRepo.findByActeurAvecLignes(acteur);
    }

    @Transactional(readOnly = true)
    public boolean peutAccederOriginal(Long idMedia, String acteur) {
        return acteur != null && ligneRepo.aAchete(acteur, idMedia);
    }
}
