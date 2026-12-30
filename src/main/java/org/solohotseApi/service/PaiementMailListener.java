package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.Commande;
import org.solohotseApi.entity.Personne;
import org.solohotseApi.event.PaiementEvents;
import org.solohotseApi.repository.ActeurRepository;
import org.solohotseApi.repository.CommandeRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.HtmlUtils;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaiementMailListener {

    private final CommandeRepository commandes;
    private final ActeurRepository acteurs;
    private final MailService mail;

    @Value("${app.front-url:http://localhost:5173}") private String front;
    @Value("${app.mail.admin-alerts:}") private String admins;

    private static String esc(String s) { return HtmlUtils.htmlEscape(s == null ? "" : s); }

    private static String page(String titre, String corps) {
        return "<div style=\"font-family:Arial,sans-serif;max-width:520px;margin:auto;padding:24px\">"
                + "<p style=\"font-size:12px;letter-spacing:2px;color:#71717a;margin:0 0 8px\">SOLOHOTSE</p>"
                + "<h1 style=\"font-size:20px;margin:0 0 16px\">" + esc(titre) + "</h1>" + corps + "</div>";
    }

    private Optional<Personne> acheteur(Commande c) {
        return acteurs.findById(c.getIdActeur()).map(Acteur::getPersonne);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void payee(PaiementEvents.CommandePayee ev) {
        Commande c = commandes.findById(ev.idCommande()).orElse(null);
        if (c == null) return;
        Personne p = acheteur(c).orElse(null);
        if (p == null || p.getEmail() == null) return;

        StringBuilder lignes = new StringBuilder("<table width=\"100%\" style=\"border-collapse:collapse;font-size:14px\">");
        c.getLignes().forEach(l -> lignes.append("<tr><td style=\"padding:6px 0;border-bottom:1px solid #e4e4e7\">Média #")
                .append(l.getIdMedia()).append(" <span style=\"color:#71717a\">(").append(esc(l.getLicence()))
                .append(")</span></td><td align=\"right\" style=\"border-bottom:1px solid #e4e4e7\">")
                .append(String.format(Locale.FRANCE, "%,.2f", l.getPrixApplique())).append("</td></tr>"));
        lignes.append("</table>");

        String corps = "<p>Bonjour " + esc(p.getNomComplet()) + ", votre paiement est confirmé.</p>" + lignes
                + "<p><b>Total : " + String.format(Locale.FRANCE, "%,.2f %s", c.getTotal(), esc(c.getDevise()))
                + "</b> · Réf. " + esc(c.getReference()) + "</p>"
                + "<p><a href=\"" + esc(front) + "/?commande=" + c.getIdCommande()
                + "\" style=\"background:#18181b;color:#fff;padding:10px 18px;border-radius:6px;text-decoration:none\">Voir ma commande</a></p>";
        mail.enfiler(p.getEmail(), "Commande " + c.getReference() + " confirmée", page("Commande confirmée", corps));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void echec(PaiementEvents.Echoue ev) {
        Commande c = commandes.findById(ev.idCommande()).orElse(null);
        if (c == null) return;
        Personne p = acheteur(c).orElse(null);
        if (p == null || p.getEmail() == null) return;
        String corps = "<p>Bonjour " + esc(p.getNomComplet()) + ", le paiement de la commande " + esc(c.getReference())
                + " n'a pas abouti. Rien n'a été débité.</p><p><a href=\"" + esc(front) + "/?commande="
                + c.getIdCommande() + "\">Réessayer le paiement</a></p>";
        mail.enfiler(p.getEmail(), "Paiement non abouti", page("Paiement non abouti", corps));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void anomalie(PaiementEvents.Anomalie ev) {
        Arrays.stream(admins.split(",")).map(String::trim).filter(s -> !s.isEmpty()).forEach(to ->
                mail.enfiler(to, "[SOLOHOTSE] Paiement à vérifier #" + ev.idPaiement(),
                        page("Paiement à vérifier", "<p>" + esc(ev.motif()) + "</p>")));
    }
}