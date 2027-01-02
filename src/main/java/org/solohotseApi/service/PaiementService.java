package org.solohotseApi.service;

import lombok.extern.slf4j.Slf4j;
import org.solohotseApi.audit.AuditTrailService;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.Commande;
import org.solohotseApi.entity.Paiement;
import org.solohotseApi.entity.Personne;
import org.solohotseApi.event.PaiementEvents;
import org.solohotseApi.integration.PripeoClient;
import org.solohotseApi.integration.PripeoClient.PripeoException;
import org.solohotseApi.repository.ActeurRepository;
import org.solohotseApi.repository.CommandeRepository;
import org.solohotseApi.repository.PaiementRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
public class PaiementService {

    private static final String EN_ATTENTE = "EN_ATTENTE_PAIEMENT";
    private static final String PAYEE = "PAYEE";
    private static final String ANNULEE = "ANNULEE";
    private static final String REMBOURSEE = "REMBOURSEE";
    private static final Duration REPRISE = Duration.ofMinutes(30);

    private final CommandeRepository commandes;
    private final PaiementRepository paiements;
    private final ActeurRepository acteurs;
    private final PripeoClient pripeo;
    private final DeviseService devises;
    private final AuditTrailService audit;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;

    @Value("${app.front-url:http://localhost:5173}") private String front;
    @Value("${pripeo.devises:EUR,USD}") private Set<String> devisesAcceptees;
    @Value("${paiement.devise-defaut:USD}") private String deviseDefaut;
    @Value("${paiement.expiration-heures:24}") private int expirationHeures;
    @Value("${pripeo.paypal-enabled:false}") private boolean paypalActif;

    private final org.solohotseApi.i18n.Messages messages;

    public PaiementService(CommandeRepository commandes, PaiementRepository paiements, ActeurRepository acteurs,
                           PripeoClient pripeo, DeviseService devises, AuditTrailService audit,
                           ApplicationEventPublisher events, PlatformTransactionManager txManager,
                           org.solohotseApi.i18n.Messages messages) {
        this.commandes = commandes;
        this.paiements = paiements;
        this.acteurs = acteurs;
        this.pripeo = pripeo;
        this.devises = devises;
        this.audit = audit;
        this.events = events;
        this.tx = new TransactionTemplate(txManager);
        this.messages = messages;
    }

    private record Prep(Paiement paiement, boolean pret) {}
    private record Init(String ref, String secret, String url, String refTransaction) {}

    private static long centimes(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
    }

    private boolean accepte(String devise) {
        return devisesAcceptees.stream().anyMatch(d -> d.trim().equalsIgnoreCase(devise));
    }

    // ======================================================================
    // 1. INITIATION  (l'appel PRIPEO se fait HORS transaction)
    // ======================================================================

    public Paiement initier(Long idCommande, Paiement.Fournisseur f, String key, Long idActeur) {
        if (!pripeo.estConfigure())
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, messages.t("erreur.paiement.psp.inactif"));
        if (f == Paiement.Fournisseur.PAYPAL && !paypalActif)
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, messages.t("erreur.paiement.paypal.inactif"));

        Prep prep;
        try {
            prep = tx.execute(s -> preparer(idCommande, f, key, idActeur));
        } catch (DataIntegrityViolationException e) {          // meme cle d'idempotence en parallele
            return paiements.findByIdCommandeAndIdempotencyKey(idCommande, key).orElseThrow(() -> e);
        }
        if (prep == null) throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        if (prep.pret()) return prep.paiement();

        final Paiement p = prep.paiement();
        final Long idP = p.getIdPaiement();
        Commande c = commandes.findById(idCommande).orElseThrow();
        Personne pers = acteurs.findById(idActeur).map(Acteur::getPersonne).orElse(null);

        final Init r;
        try {
            r = appeler(p, c, pers);
        } catch (PripeoException e) {
            log.error("Initiation paiement #{} echouee : {}", idP, e.getMessage());
            tx.executeWithoutResult(s -> paiements.findById(idP).ifPresent(x -> {
                x.setStatut(Paiement.Statut.ECHEC);
                x.setErreur(tronquer(e.getMessage()));
            }));
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, messages.t("erreur.paiement.psp.indisponible"));
        }

        return tx.execute(s -> {
            Paiement x = paiements.findById(idP).orElseThrow();
            x.setRefExterne(r.ref());
            x.setRefTransaction(r.refTransaction());
            x.setSecretClient(r.secret());
            x.setUrlApprobation(r.url());
            x.setStatut(Paiement.Statut.EN_ATTENTE);
            audit.log("PAIEMENT_INITIE", "COMMANDE", idCommande,
                    f.name() + " " + x.getMontant() + " " + x.getDevise());
            return x;
        });
    }

    private Prep preparer(Long idCommande, Paiement.Fournisseur f, String key, Long idActeur) {
        // Verrou de ligne sur la commande : serialise les initiations concurrentes
        // (doublon de reference, deux paiements EN_ATTENTE simultanes) tant que la
        // transaction de preparation n'est pas terminee.
        Commande c = commandes.findForUpdate(idCommande)
                .filter(x -> idActeur.equals(x.getIdActeur()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, messages.t("erreur.paiement.commande.introuvable")));

        var deja = paiements.findByIdCommandeAndIdempotencyKey(idCommande, key);
        if (deja.isPresent()) return new Prep(deja.get(), true);

        if (!EN_ATTENTE.equals(c.getStatut()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, messages.t("erreur.paiement.commande.non.payable"));

        var recent = paiements.findFirstByIdCommandeAndFournisseurAndStatutAndCreeLeAfterOrderByCreeLeDesc(
                idCommande, f, Paiement.Statut.EN_ATTENTE, LocalDateTime.now().minus(REPRISE));
        if (recent.isPresent()) return new Prep(recent.get(), true);

        if (c.getReference() == null || c.getReference().isBlank()) {
            c.setReference(String.format("SOLO-%06d", c.getIdCommande()));       // commandes anterieures sans reference
            commandes.save(c);
        }

        String devSrc = c.getDevise().trim().toUpperCase();
        BigDecimal montant = c.getTotal();
        String devPay = devSrc;
        if (!accepte(devSrc)) {                                                   // ex. MGA : conversion fixee ici
            devPay = deviseDefaut.toUpperCase();
            try {
                montant = (BigDecimal) devises.convertir(c.getTotal(), devSrc, devPay).get("montant");
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, messages.t("erreur.paiement.devise.non.convertible", devSrc));
            }
        }
        if (montant == null || montant.signum() <= 0)
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, messages.t("erreur.paiement.montant.invalide"));

        Paiement p = paiements.save(Paiement.builder()
                .idCommande(idCommande).idActeur(idActeur).fournisseur(f).idempotencyKey(key)
                .montant(montant.setScale(2, RoundingMode.HALF_UP)).devise(devPay)
                .montantCommande(devPay.equals(devSrc) ? null : c.getTotal())
                .deviseCommande(devPay.equals(devSrc) ? null : devSrc)
                .build());
        return new Prep(p, false);
    }

    private Init appeler(Paiement p, Commande c, Personne pers) {
        long cts = centimes(p.getMontant());
        String desc = "Commande " + c.getReference();
        String nom = pers != null ? pers.getNomComplet() : c.getNomActeurSnapshot();
        String email = pers != null ? pers.getEmail() : null;

        if (p.getFournisseur() == Paiement.Fournisseur.CARTE) {
            var x = pripeo.creerCarte(cts, p.getDevise(), c.getReference(), desc, nom, email);
            if (x.paymentId() == null || x.clientSecret() == null) throw new PripeoException("Reponse carte incomplete", null);
            return new Init(x.paymentId(), x.clientSecret(), null, null);
        }
        String retour = front + "/?commande=" + c.getIdCommande() + "&paiement=" + p.getIdPaiement();
        var x = pripeo.creerPaypal(cts, p.getDevise(), c.getReference(), desc, nom, email,
                retour + "&pp=ok", retour + "&pp=annule");
        if (x.orderId() == null || x.lienApprobation() == null) throw new PripeoException("Reponse PayPal incomplete", null);
        // transactionId (Long chez PRIPEO) : stocké en String pour le rapprochement serveur
        return new Init(x.orderId(), null, x.lienApprobation(),
                x.transactionId() == null ? null : String.valueOf(x.transactionId()));
    }

    // ======================================================================
    // 2. VERIFICATION  (le serveur interroge PRIPEO : le navigateur ne prouve rien)
    // ======================================================================

    @Transactional
    public Paiement verifier(Long idPaiement, Long idActeur, boolean staff) {
        Paiement p = charger(idPaiement, idActeur, staff);
        if (p.getStatut() == Paiement.Statut.EN_ATTENTE) {
            try {
                if (p.getFournisseur() == Paiement.Fournisseur.CARTE) {
                    verifierCarte(p);
                } else if (p.getFournisseur() == Paiement.Fournisseur.PAYPAL
                        && p.getRefTransaction() != null) {
                    // Rapprochement serveur PayPal : la capture peut avoir réussi
                    // sans que la reponse nous soit parvenue.
                    verifierPaypal(p);
                }
            } catch (PripeoException e) {
                log.warn("Verification paiement #{} impossible : {}", idPaiement, e.getMessage());   // le suivi reessaiera
            }
        }
        return p;
    }

    /** Rapprochement PayPal : verifie le montant reellement capture chez PRIPEO. */
    private void verifierPaypal(Paiement p) {
        var t = pripeo.transaction(p.getRefTransaction());
        if ("reussi".equalsIgnoreCase(t.statut())) {
            // montant/devise/reference valides par finaliser (ANOMALIE si ecart)
            finaliser(p, t.montantTotal(), t.devise(), t.referenceCommande(), t.commissionPripeo());
        }
    }

    private void verifierCarte(Paiement p) {
        var t = pripeo.transaction(p.getRefExterne());
        String statut = t.statut() == null ? "" : t.statut().toLowerCase();
        switch (statut) {
            case "reussi" -> finaliser(p, t.montantTotal(), t.devise(), t.referenceCommande(), t.commissionPripeo());
            case "echoue" -> {
                p.setStatut(Paiement.Statut.ECHEC);
                events.publishEvent(new PaiementEvents.Echoue(p.getIdCommande()));
            }
            default -> { /* en_attente : on reessaiera */ }
        }
    }

    @Transactional
    public Paiement capturer(Long idPaiement, Long idActeur) {
        Paiement p = charger(idPaiement, idActeur, false);
        if (p.getFournisseur() == Paiement.Fournisseur.PAYPAL && p.getStatut() == Paiement.Statut.EN_ATTENTE) {
            try {
                var r = pripeo.capturerPaypal(p.getRefExterne());
                if ("reussi".equalsIgnoreCase(r.statut())) {
                    // Rapprochement serveur : le montant capture chez PRIPEO est
                    // verifie avant de passer la commande a PAYEE (comme la carte).
                    if (p.getRefTransaction() != null) {
                        verifierPaypal(p);
                    } else {
                        finaliser(p, null, null, null, null);
                    }
                }
            } catch (PripeoException e) {
                log.error("Capture PayPal #{} echouee : {}", idPaiement, e.getMessage());
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, messages.t("erreur.paiement.capture.impossible"));
            }
        }
        return p;
    }

    /** Seul endroit qui passe une commande a PAYEE, sous verrou de ligne : pas de double confirmation. */
    private void finaliser(Paiement p, Long cts, String devise, String ref, Long commissionCts) {
        Commande c = commandes.findForUpdate(p.getIdCommande()).orElseThrow();

        if (cts != null && (cts != centimes(p.getMontant())
                || devise == null || !p.getDevise().equalsIgnoreCase(devise)
                || (ref != null && c.getReference() != null && !ref.equals(c.getReference())))) {
            p.setStatut(Paiement.Statut.ANOMALIE);
            p.setErreur(tronquer("Ecart montant/devise/reference : recu " + cts + " " + devise + " / " + ref));
            events.publishEvent(new PaiementEvents.Anomalie(p.getIdPaiement(), p.getErreur()));
            return;
        }

        if (!EN_ATTENTE.equals(c.getStatut())) {                   // deja payee (autre paiement) ou annulee
            p.setStatut(Paiement.Statut.ANOMALIE);
            p.setErreur("Paiement recu alors que la commande est " + c.getStatut());
            events.publishEvent(new PaiementEvents.Anomalie(p.getIdPaiement(), p.getErreur() + " : remboursement a prevoir"));
            return;
        }

        p.setStatut(Paiement.Statut.CONFIRME);
        p.setConfirmeLe(LocalDateTime.now());
        p.setSecretClient(null);
        p.setCommission(BigDecimal.valueOf(commissionCts == null ? 0L : commissionCts, 2));

        c.setStatut(PAYEE);
        c.setPayeLe(LocalDateTime.now());
        c.setReferencePaiement(p.getRefExterne());
        commandes.save(c);

        audit.log("PAIEMENT_CONFIRME", "COMMANDE", c.getIdCommande(), p.getFournisseur().name());
        events.publishEvent(new PaiementEvents.CommandePayee(c.getIdCommande()));
    }

    // ======================================================================
    // 3. REMBOURSEMENT  (carte, remboursement total)
    // ======================================================================

    @Transactional
    public void rembourser(Long idPaiement, String raison) {
        Paiement p = paiements.findForUpdate(idPaiement)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (p.getStatut() != Paiement.Statut.CONFIRME || p.getFournisseur() != Paiement.Fournisseur.CARTE)
            throw new ResponseStatusException(HttpStatus.CONFLICT, messages.t("erreur.paiement.remboursement.impossible"));
        try {
            pripeo.rembourser(p.getRefExterne(), null, raison);
        } catch (PripeoException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, messages.t("erreur.paiement.remboursement.refuse"));
        }
        p.setStatut(Paiement.Statut.REMBOURSE);
        Commande c = commandes.findForUpdate(p.getIdCommande()).orElseThrow();
        c.setStatut(REMBOURSEE);                                   // le droit de telechargement disparait (commande PAYEE exigee)
        commandes.save(c);
        audit.log("REMBOURSEMENT", "COMMANDE", c.getIdCommande(), raison == null ? "" : raison);
    }

    // ======================================================================
    // 4. RAPPROCHEMENT + EXPIRATION  (filet de securite, toutes les minutes)
    // ======================================================================

    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void reconcilier() {
        LocalDateTime limite = LocalDateTime.now().minusHours(expirationHeures);

        if (pripeo.estConfigure()) {
            for (Paiement p : paiements.lockCartesEnAttente(limite)) {
                try { verifierCarte(p); }
                catch (Exception e) { log.warn("Rapprochement #{} : {}", p.getIdPaiement(), e.getMessage()); }
            }
            // PayPal : si la capture a abouti chez PRIPEO mais que notre reponse
            // a ete perdue, le rapprochement serveur finalise la commande.
            for (Paiement p : paiements.lockPaypalEnAttente(limite)) {
                try { verifierPaypal(p); }
                catch (Exception e) { log.warn("Rapprochement PayPal #{} : {}", p.getIdPaiement(), e.getMessage()); }
            }
        }

        for (Commande c : commandes.findPayablesCreeesAvant(limite)) {
            c.setStatut(ANNULEE);
            commandes.save(c);
            paiements.findByIdCommandeAndStatutIn(c.getIdCommande(),
                            List.of(Paiement.Statut.INITIE, Paiement.Statut.EN_ATTENTE))
                    .forEach(x -> x.setStatut(Paiement.Statut.EXPIRE));
            audit.log("COMMANDE_EXPIREE", "COMMANDE", c.getIdCommande(), "impayee apres " + expirationHeures + " h");
        }
    }

    // ======================================================================
    // 5. LECTURE
    // ======================================================================

    @Transactional(readOnly = true)
    public Page<Paiement> liste(Paiement.Statut statut, Pageable pageable) {
        return statut == null ? paiements.findAll(pageable) : paiements.findByStatut(statut, pageable);
    }

    @Transactional(readOnly = true)
    public List<Commande> commandesDe(Collection<Long> ids) {
        return commandes.findAllById(ids);
    }

    @Transactional(readOnly = true)
    public String statutCommande(Long idCommande) {
        return commandes.findById(idCommande).map(Commande::getStatut).orElse("INCONNU");
    }

    private Paiement charger(Long id, Long idActeur, boolean staff) {
        Paiement p = paiements.findForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!staff && !p.getIdActeur().equals(idActeur))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return p;
    }

    private static String tronquer(String s) {
        return s == null ? null : s.substring(0, Math.min(500, s.length()));
    }
}