package org.solohotseApi.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.solohotseApi.entity.*;
import org.solohotseApi.repository.ActeurRepository;
import org.solohotseApi.repository.CommandeRepository;
import org.solohotseApi.service.EmailOutboxService;
import org.solohotseApi.service.EmailTemplates;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.HtmlUtils;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class MailListeners {

    private final CommandeRepository commandes;
    private final ActeurRepository acteurs;
    private final EmailOutboxService emailOutbox;

    @Value("${app.front-url}")
    private String front;

    @Value("${app.mail.admin-alerts:}")
    private List<String> admins;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onCommandePayee(CommandePayeeEvent ev) {
        try {
            Commande c = commandes.findById(ev.idCommande()).orElseThrow();
            Acteur a = acteurs.findById(c.getIdActeur()).orElseThrow();
            Personne p = a.getPersonne();
            if (p == null || p.getEmail() == null) {
                log.warn("Email commande #{} : pas d'email pour acteur #{}", c.getIdCommande(), a.getIdActeur());
                return;
            }

            List<EmailTemplates.Ligne> lignes = c.getLignes().stream()
                    .map(l -> new EmailTemplates.Ligne(
                            l.getTitreSnapshot() != null ? l.getTitreSnapshot() : "Média #" + l.getIdMedia(),
                            l.getLicence(),
                            l.getPrixApplique()))
                    .toList();

            emailOutbox.enqueue(
                    p.getEmail(),
                    "Commande " + c.getReference() + " confirmée",
                    EmailTemplates.commandePayee(
                            p.getNomComplet(),
                            c.getReference(),
                            lignes,
                            c.getTotal(),
                            c.getDevise(),
                            front + "/?commande=" + c.getIdCommande()));

            log.info("Email confirmation enfilé pour commande #{}", c.getIdCommande());
        } catch (Exception e) {
            log.error("Erreur email commande #{} : {}", ev.idCommande(), e.getMessage(), e);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPaiementEchoue(PaiementEchoueEvent ev) {
        try {
            Commande c = commandes.findById(ev.idCommande()).orElseThrow();
            Acteur a = acteurs.findById(c.getIdActeur()).orElseThrow();
            Personne p = a.getPersonne();
            if (p == null || p.getEmail() == null) return;

            emailOutbox.enqueue(
                    p.getEmail(),
                    "Paiement de la commande " + c.getReference() + " non abouti",
                    EmailTemplates.paiementEchoue(
                            p.getNomComplet(),
                            c.getReference(),
                            front + "/?commande=" + c.getIdCommande()));
        } catch (Exception e) {
            log.error("Erreur email échec paiement #{} : {}", ev.idCommande(), e.getMessage());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async
    public void onResetDemande(ResetDemandeEvent ev) {
        try {
            Acteur a = acteurs.findById(ev.idActeur()).orElseThrow();
            Personne p = a.getPersonne();
            if (p == null || p.getEmail() == null) return;

            emailOutbox.enqueue(
                    p.getEmail(),
                    "Réinitialisation de votre mot de passe SOLOHOTSE",
                    EmailTemplates.reset(
                            p.getNomComplet(),
                            front + "/reset-password?token=" + ev.token()));

            log.info("Email reset enfilé pour acteur #{}", ev.idActeur());
        } catch (Exception e) {
            log.error("Erreur email reset #{} : {}", ev.idActeur(), e.getMessage());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async
    public void onPaiementAnomalie(PaiementAnomalieEvent ev) {
        try {
            if (admins == null || admins.isEmpty()) {
                log.warn("Paiement anomalie #{} : aucun admin configuré pour alerter", ev.idPaiement());
                return;
            }
            for (String to : admins) {
                emailOutbox.enqueue(
                        to,
                        "[SOLOHOTSE] Paiement à vérifier #" + ev.idPaiement(),
                        "<p>" + HtmlUtils.htmlEscape(ev.motif()) + "</p>");
            }
        } catch (Exception e) {
            log.error("Erreur email anomalie #{} : {}", ev.idPaiement(), e.getMessage());
        }
    }
}