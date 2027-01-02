package org.solohotseApi.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.Commande;
import org.solohotseApi.entity.Paiement;
import org.solohotseApi.event.PaiementEvents;
import org.solohotseApi.repository.ActeurRepository;
import org.solohotseApi.repository.CommandeRepository;
import org.solohotseApi.repository.PaiementRepository;
import org.solohotseApi.integration.PripeoClient;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Paiement avec PSP simulé ({@code PripeoClient} mocké) :
 * <ul>
 *   <li>initiation : verrou de commande, idempotence (clé + paiement récent),
 *       contrôle propriétaire/statut/montant/devise, conversion MGA→USD ;</li>
 *   <li>vérification carte : rapprochement serveur du montant réellement
 *       débité — écart → ANOMALIE (commande inchangée) ;</li>
 *   <li>PayPal : capture puis rapprochement serveur du montant capturé
 *       (transaction_id) ; écart → ANOMALIE avec remboursement à prévoir ;</li>
 *   <li>rapprochement programmé + expiration des commandes impayées.</li>
 * </ul>
 */
class PaiementServicePspSimuleTest {

    private static final String EN_ATTENTE = "EN_ATTENTE_PAIEMENT";
    private static final String PAYEE = "PAYEE";

    private final CommandeRepository commandes = mock(CommandeRepository.class);
    private final PaiementRepository paiements = mock(PaiementRepository.class);
    private final ActeurRepository acteurs = mock(ActeurRepository.class);
    private final PripeoClient pripeo = mock(PripeoClient.class);
    private final DeviseService devises = mock(DeviseService.class);
    private final org.solohotseApi.audit.AuditTrailService audit = mock(org.solohotseApi.audit.AuditTrailService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);

    private PaiementService service;

    @BeforeEach
    void setUp() {
        when(txManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(new SimpleTransactionStatus());
        service = new PaiementService(commandes, paiements, acteurs, pripeo, devises, audit, events, txManager, messages());
        ReflectionTestUtils.setField(service, "devisesAcceptees", Set.of("EUR", "USD"));
        ReflectionTestUtils.setField(service, "deviseDefaut", "USD");
        ReflectionTestUtils.setField(service, "expirationHeures", 24);
        ReflectionTestUtils.setField(service, "paypalActif", true);
        ReflectionTestUtils.setField(service, "front", "http://front");
        when(pripeo.estConfigure()).thenReturn(true);
    }

    // ── données ──────────────────────────────────────────────────────────

    private Commande commande() {
        return Commande.builder()
                .idCommande(10L).acteur("2").idActeur(2L)
                .statut(EN_ATTENTE)
                .total(new BigDecimal("25.00")).devise("EUR")
                .reference("SOLO-000010")
                .build();
    }

    private Paiement paiementCarte() {
        return Paiement.builder()
                .idPaiement(500L).idCommande(10L).idActeur(2L)
                .fournisseur(Paiement.Fournisseur.CARTE)
                .statut(Paiement.Statut.EN_ATTENTE)
                .refExterne("pay_1")
                .montant(new BigDecimal("25.00")).devise("EUR")
                .build();
    }

    private Paiement paiementPaypal() {
        Paiement p = Paiement.builder()
                .idPaiement(501L).idCommande(10L).idActeur(2L)
                .fournisseur(Paiement.Fournisseur.PAYPAL)
                .statut(Paiement.Statut.EN_ATTENTE)
                .refExterne("order_1")
                .refTransaction("tx_9")
                .montant(new BigDecimal("25.00")).devise("EUR")
                .build();
        return p;
    }

    private void commandePayable() {
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(commande()));
        when(commandes.findById(10L)).thenReturn(Optional.of(commande()));
        when(paiements.findByIdCommandeAndIdempotencyKey(10L, "key-1")).thenReturn(Optional.empty());
        when(paiements.findFirstByIdCommandeAndFournisseurAndStatutAndCreeLeAfterOrderByCreeLeDesc(
                eq(10L), any(), any(), any())).thenReturn(Optional.empty());
        when(acteurs.findById(2L)).thenReturn(Optional.of(new Acteur()));
    }

    // ── initiation ───────────────────────────────────────────────────────

    @Test
    void initierCarte_passeEnAttenteAvecRefEtSecret() {
        commandePayable();
        Paiement initie = Paiement.builder()
                .idPaiement(500L).idCommande(10L).idActeur(2L)
                .fournisseur(Paiement.Fournisseur.CARTE)
                .statut(Paiement.Statut.INITIE)
                .idempotencyKey("key-1")
                .montant(new BigDecimal("25.00")).devise("EUR")
                .build();
        when(paiements.save(any(Paiement.class))).thenAnswer(inv -> {
            Paiement p = inv.getArgument(0);
            p.setIdPaiement(500L);
            return p;
        });
        when(paiements.findById(500L)).thenAnswer(inv -> Optional.of(initie));
        when(pripeo.creerCarte(2500L, "EUR", "SOLO-000010", "Commande SOLO-000010", null, null))
                .thenReturn(new PripeoClient.CarteRes("pay_1", "secret_1", null, null, null, "EUR", null));

        Paiement p = service.initier(10L, Paiement.Fournisseur.CARTE, "key-1", 2L);

        assertThat(p.getStatut()).isEqualTo(Paiement.Statut.EN_ATTENTE);
        assertThat(p.getRefExterne()).isEqualTo("pay_1");
        assertThat(p.getSecretClient()).isEqualTo("secret_1");
        assertThat(p.getMontant()).isEqualByComparingTo("25.00");
        verify(pripeo).creerCarte(eq(2500L), eq("EUR"), eq("SOLO-000010"), any(), any(), any());
        verify(audit).log(eq("PAIEMENT_INITIE"), eq("COMMANDE"), eq(10L), any());
    }

    @Test
    void initierStockeLeTransactionIdPayPal_pourLeRapprochementServeur() {
        commandePayable();
        Paiement initie = Paiement.builder()
                .idPaiement(501L).idCommande(10L).idActeur(2L)
                .fournisseur(Paiement.Fournisseur.PAYPAL)
                .statut(Paiement.Statut.INITIE)
                .montant(new BigDecimal("25.00")).devise("EUR")
                .build();
        when(paiements.save(any(Paiement.class))).thenAnswer(inv -> {
            Paiement p = inv.getArgument(0);
            p.setIdPaiement(501L);
            return p;
        });
        when(paiements.findById(501L)).thenAnswer(inv -> Optional.of(initie));
        when(pripeo.creerPaypal(eq(2500L), eq("EUR"), eq("SOLO-000010"), any(), any(), any(), any(), any()))
                .thenReturn(new PripeoClient.PaypalRes("order_1", "https://approve", 9L, 2500L, 100L));

        Paiement p = service.initier(10L, Paiement.Fournisseur.PAYPAL, "key-1", 2L);

        assertThat(p.getRefExterne()).isEqualTo("order_1");
        assertThat(p.getRefTransaction()).isEqualTo("9");        // transactionId Long → String (base du rapprochement serveur)
        assertThat(p.getUrlApprobation()).isEqualTo("https://approve");
    }

    @Test
    void initier_memeCleDidempotence_renvoieLePaiementExistantSansReappelerLePsp() {
        Paiement existant = paiementCarte();
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(commande()));
        when(paiements.findByIdCommandeAndIdempotencyKey(10L, "key-1")).thenReturn(Optional.of(existant));

        Paiement p = service.initier(10L, Paiement.Fournisseur.CARTE, "key-1", 2L);

        assertThat(p).isSameAs(existant);
        verify(pripeo, never()).creerCarte(anyLong(), any(), any(), any(), any(), any());
    }

    @Test
    void initier_commandeDunAutreActeur_estRefuse() {
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(commande()));   // idActeur 2
        when(paiements.findByIdCommandeAndIdempotencyKey(10L, "key-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.initier(10L, Paiement.Fournisseur.CARTE, "key-1", 99L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404");
    }

    @Test
    void initier_commandeNonPayable_estRefuse() {
        Commande payee = commande();
        payee.setStatut(PAYEE);
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(payee));
        when(paiements.findByIdCommandeAndIdempotencyKey(10L, "key-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.initier(10L, Paiement.Fournisseur.CARTE, "key-1", 2L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409");
    }

    @Test
    void initier_paypalDesactive_estRefuse() {
        ReflectionTestUtils.setField(service, "paypalActif", false);

        assertThatThrownBy(() -> service.initier(10L, Paiement.Fournisseur.PAYPAL, "key-1", 2L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("422");
    }

    @Test
    void initier_pripeoNonConfigure_estRefuse() {
        when(pripeo.estConfigure()).thenReturn(false);

        assertThatThrownBy(() -> service.initier(10L, Paiement.Fournisseur.CARTE, "key-1", 2L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("503");
    }

    @Test
    void initier_deviseNonAcceptee_convertisVersLaDeviseParDefaut() {
        Commande mga = Commande.builder()
                .idCommande(10L).acteur("2").idActeur(2L)
                .statut(EN_ATTENTE)
                .total(new BigDecimal("100000.00")).devise("MGA")
                .reference("SOLO-000010")
                .build();
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(mga));
        when(commandes.findById(10L)).thenReturn(Optional.of(mga));
        when(paiements.findByIdCommandeAndIdempotencyKey(10L, "key-1")).thenReturn(Optional.empty());
        when(paiements.findFirstByIdCommandeAndFournisseurAndStatutAndCreeLeAfterOrderByCreeLeDesc(
                eq(10L), any(), any(), any())).thenReturn(Optional.empty());
        when(acteurs.findById(2L)).thenReturn(Optional.of(new Acteur()));
        when(devises.convertir(new BigDecimal("100000.00"), "MGA", "USD"))
                .thenReturn(Map.of("montant", new BigDecimal("20.00"), "devise", "USD"));

        Paiement initie = Paiement.builder()
                .idPaiement(502L).idCommande(10L).idActeur(2L)
                .fournisseur(Paiement.Fournisseur.CARTE)
                .statut(Paiement.Statut.INITIE)
                .montant(new BigDecimal("20.00")).devise("USD")
                .montantCommande(new BigDecimal("100000.00")).deviseCommande("MGA")
                .build();
        when(paiements.save(any(Paiement.class))).thenAnswer(inv -> {
            Paiement p = inv.getArgument(0);
            p.setIdPaiement(502L);
            return p;
        });
        when(paiements.findById(502L)).thenAnswer(inv -> Optional.of(initie));
        when(pripeo.creerCarte(2000L, "USD", "SOLO-000010", "Commande SOLO-000010", null, null))
                .thenReturn(new PripeoClient.CarteRes("pay_2", "secret_2", null, null, null, "USD", null));

        Paiement p = service.initier(10L, Paiement.Fournisseur.CARTE, "key-1", 2L);

        assertThat(p.getMontant()).isEqualByComparingTo("20.00");
        assertThat(p.getDevise()).isEqualTo("USD");
        assertThat(p.getMontantCommande()).isEqualByComparingTo("100000.00");
        assertThat(p.getDeviseCommande()).isEqualTo("MGA");
    }

    @Test
    void initier_montantInvalide_estRefuse() {
        Commande gratuite = commande();
        gratuite.setTotal(BigDecimal.ZERO);
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(gratuite));
        when(paiements.findByIdCommandeAndIdempotencyKey(10L, "key-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.initier(10L, Paiement.Fournisseur.CARTE, "key-1", 2L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("422");
    }

    @Test
    void initier_pspIndisponible_lePaiementPasseEnEchecEtRenvoie502() {
        commandePayable();
        Paiement initie = Paiement.builder()
                .idPaiement(500L).idCommande(10L).idActeur(2L)
                .fournisseur(Paiement.Fournisseur.CARTE)
                .statut(Paiement.Statut.INITIE)
                .montant(new BigDecimal("25.00")).devise("EUR")
                .build();
        when(paiements.save(any(Paiement.class))).thenAnswer(inv -> {
            Paiement p = inv.getArgument(0);
            p.setIdPaiement(500L);
            return p;
        });
        when(paiements.findById(500L)).thenAnswer(inv -> Optional.of(initie));
        when(pripeo.creerCarte(anyLong(), any(), any(), any(), any(), any()))
                .thenThrow(new PripeoClient.PripeoException("PRIPEO injoignable", null));

        assertThatThrownBy(() -> service.initier(10L, Paiement.Fournisseur.CARTE, "key-1", 2L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("502");

        assertThat(initie.getStatut()).isEqualTo(Paiement.Statut.ECHEC);
        assertThat(initie.getErreur()).contains("injoignable");
    }

    // ── vérification carte (rapprochement serveur du montant) ────────────

    @Test
    void verifier_carteReussie_montantOK_passeLaCommandeEnPayee() {
        Paiement p = paiementCarte();
        when(paiements.findForUpdate(500L)).thenReturn(Optional.of(p));
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(commande()));
        when(pripeo.transaction("pay_1")).thenReturn(new PripeoClient.TransactionRes(
                "pay_1", 2500L, 50L, 2450L, "EUR", "reussi", "SOLO-000010"));

        Paiement r = service.verifier(500L, 2L, false);

        assertThat(r.getStatut()).isEqualTo(Paiement.Statut.CONFIRME);
        assertThat(r.getCommission()).isEqualByComparingTo("0.50");
        verify(commandes).save(any(Commande.class));
        verify(events).publishEvent(any(PaiementEvents.CommandePayee.class));
    }

    @Test
    void verifier_ecartDeMontant_paiementEnAnomalieEtCommandeInchangee() {
        Paiement p = paiementCarte();
        Commande c = commande();
        when(paiements.findForUpdate(500L)).thenReturn(Optional.of(p));
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(c));
        when(pripeo.transaction("pay_1")).thenReturn(new PripeoClient.TransactionRes(
                "pay_1", 9999L, 50L, 9949L, "EUR", "reussi", "SOLO-000010"));

        Paiement r = service.verifier(500L, 2L, false);

        assertThat(r.getStatut()).isEqualTo(Paiement.Statut.ANOMALIE);
        assertThat(r.getErreur()).contains("Ecart");
        assertThat(c.getStatut()).isEqualTo(EN_ATTENTE);          // pas de commande payée au mauvais prix
        verify(events).publishEvent(any(PaiementEvents.Anomalie.class));
        verify(events, never()).publishEvent(any(PaiementEvents.CommandePayee.class));
    }

    @Test
    void verifier_referenceDeCommandeEcartee_paiementEnAnomalie() {
        Paiement p = paiementCarte();
        when(paiements.findForUpdate(500L)).thenReturn(Optional.of(p));
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(commande()));
        when(pripeo.transaction("pay_1")).thenReturn(new PripeoClient.TransactionRes(
                "pay_1", 2500L, 50L, 2450L, "EUR", "reussi", "AUTRE-REF"));

        Paiement r = service.verifier(500L, 2L, false);

        assertThat(r.getStatut()).isEqualTo(Paiement.Statut.ANOMALIE);
    }

    @Test
    void verifier_carteEchouee_paiementEnEchec() {
        Paiement p = paiementCarte();
        when(paiements.findForUpdate(500L)).thenReturn(Optional.of(p));
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(commande()));
        when(pripeo.transaction("pay_1")).thenReturn(new PripeoClient.TransactionRes(
                "pay_1", 2500L, null, null, "EUR", "echoue", "SOLO-000010"));

        Paiement r = service.verifier(500L, 2L, false);

        assertThat(r.getStatut()).isEqualTo(Paiement.Statut.ECHEC);
        verify(events).publishEvent(any(PaiementEvents.Echoue.class));
    }

    @Test
    void verifier_paiementDunAutreActeur_estRefuse() {
        when(paiements.findForUpdate(500L)).thenReturn(Optional.of(paiementCarte()));   // idActeur 2

        assertThatThrownBy(() -> service.verifier(500L, 3L, false))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404");
    }

    // ── PayPal : capture + rapprochement serveur ─────────────────────────

    @Test
    void capturer_paypalReussi_leMontantCaptureEstVerifie() {
        Paiement p = paiementPaypal();
        Commande c = commande();
        when(paiements.findForUpdate(501L)).thenReturn(Optional.of(p));
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(c));
        when(pripeo.capturerPaypal("order_1"))
                .thenReturn(new PripeoClient.CaptureRes("order_1", "cap_1", "reussi", null));
        when(pripeo.transaction("tx_9")).thenReturn(new PripeoClient.TransactionRes(
                "tx_9", 2500L, 100L, 2400L, "EUR", "reussi", "SOLO-000010"));

        Paiement r = service.capturer(501L, 2L);

        assertThat(r.getStatut()).isEqualTo(Paiement.Statut.CONFIRME);
        assertThat(c.getStatut()).isEqualTo(PAYEE);
        verify(events).publishEvent(any(PaiementEvents.CommandePayee.class));
    }

    @Test
    void capturer_paypalEcartDeMontant_paiementEnAnomalie() {
        Paiement p = paiementPaypal();
        Commande c = commande();
        when(paiements.findForUpdate(501L)).thenReturn(Optional.of(p));
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(c));
        when(pripeo.capturerPaypal("order_1"))
                .thenReturn(new PripeoClient.CaptureRes("order_1", "cap_1", "reussi", null));
        when(pripeo.transaction("tx_9")).thenReturn(new PripeoClient.TransactionRes(
                "tx_9", 100L, null, null, "EUR", "reussi", "SOLO-000010"));   // 1.00 au lieu de 25.00

        Paiement r = service.capturer(501L, 2L);

        assertThat(r.getStatut()).isEqualTo(Paiement.Statut.ANOMALIE);
        assertThat(c.getStatut()).isEqualTo(EN_ATTENTE);
        verify(events).publishEvent(any(PaiementEvents.Anomalie.class));
    }

    @Test
    void capturer_paypalSansTransactionId_consommeLeCheminHistorique() {
        Paiement p = paiementPaypal();
        p.setRefTransaction(null);   // paiement créé avant le champ refTransaction
        Commande c = commande();
        when(paiements.findForUpdate(501L)).thenReturn(Optional.of(p));
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(c));
        when(pripeo.capturerPaypal("order_1"))
                .thenReturn(new PripeoClient.CaptureRes("order_1", "cap_1", "reussi", null));

        Paiement r = service.capturer(501L, 2L);

        // Montant non vérifiable chez le PSP : on ne bloque pas un paiement capturé
        assertThat(r.getStatut()).isEqualTo(Paiement.Statut.CONFIRME);
        verify(pripeo, never()).transaction(any());
    }

    @Test
    void capturer_paypalEchecPsp_renvoie502() {
        Paiement p = paiementPaypal();
        when(paiements.findForUpdate(501L)).thenReturn(Optional.of(p));
        when(pripeo.capturerPaypal("order_1"))
                .thenThrow(new PripeoClient.PripeoException("PRIPEO injoignable", null));

        assertThatThrownBy(() -> service.capturer(501L, 2L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("502");
    }

    @Test
    void verifier_paypalDejaCaptureChezLePsp_estReconcilie() {
        Paiement p = paiementPaypal();
        Commande c = commande();
        when(paiements.findForUpdate(501L)).thenReturn(Optional.of(p));
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(c));
        when(pripeo.transaction("tx_9")).thenReturn(new PripeoClient.TransactionRes(
                "tx_9", 2500L, 100L, 2400L, "EUR", "reussi", "SOLO-000010"));

        Paiement r = service.verifier(501L, 2L, false);

        assertThat(r.getStatut()).isEqualTo(Paiement.Statut.CONFIRME);
        assertThat(c.getStatut()).isEqualTo(PAYEE);
    }

    // ── rapprochement programmé + expiration ─────────────────────────────

    @Test
    void reconcilier_paypalCaptureChezLePsp_finaliseLaCommande() {
        Paiement p = paiementPaypal();
        Commande c = commande();
        when(paiements.lockCartesEnAttente(any())).thenReturn(List.of());
        when(paiements.lockPaypalEnAttente(any())).thenReturn(List.of(p));
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(c));
        when(pripeo.transaction("tx_9")).thenReturn(new PripeoClient.TransactionRes(
                "tx_9", 2500L, 100L, 2400L, "EUR", "reussi", "SOLO-000010"));

        service.reconcilier();

        assertThat(p.getStatut()).isEqualTo(Paiement.Statut.CONFIRME);
        assertThat(c.getStatut()).isEqualTo(PAYEE);
    }

    @Test
    void reconcilier_commandeImpayeeDepuis24h_estAnnulee() {
        when(paiements.lockCartesEnAttente(any())).thenReturn(List.of());
        when(paiements.lockPaypalEnAttente(any())).thenReturn(List.of());
        Commande vieille = commande();
        when(commandes.findPayablesCreeesAvant(any())).thenReturn(List.of(vieille));
        Paiement initie = Paiement.builder()
                .idPaiement(503L).idCommande(10L).idActeur(2L)
                .fournisseur(Paiement.Fournisseur.CARTE)
                .statut(Paiement.Statut.INITIE)
                .build();
        when(paiements.findByIdCommandeAndStatutIn(eq(10L), any())).thenReturn(List.of(initie));

        service.reconcilier();

        assertThat(vieille.getStatut()).isEqualTo("ANNULEE");
        assertThat(initie.getStatut()).isEqualTo(Paiement.Statut.EXPIRE);
        verify(audit).log(eq("COMMANDE_EXPIREE"), eq("COMMANDE"), eq(10L), any());
    }

    // ── remboursement ────────────────────────────────────────────────────

    @Test
    void rembourser_paiementNonConfirme_estRefuse() {
        Paiement p = paiementCarte();   // EN_ATTENTE
        when(paiements.findForUpdate(500L)).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.rembourser(500L, "test"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409");
    }

    @Test
    void rembourser_paiementConfirme_appelleLePspEtRembourse() {
        Paiement p = paiementCarte();
        p.setStatut(Paiement.Statut.CONFIRME);
        Commande c = commande();
        c.setStatut(PAYEE);
        when(paiements.findForUpdate(500L)).thenReturn(Optional.of(p));
        when(commandes.findForUpdate(10L)).thenReturn(Optional.of(c));

        service.rembourser(500L, "erreur client");

        verify(pripeo).rembourser(eq("pay_1"), eq(null), eq("erreur client"));
        assertThat(p.getStatut()).isEqualTo(Paiement.Statut.REMBOURSE);
        assertThat(c.getStatut()).isEqualTo("REMBOURSEE");
    }

    private static org.solohotseApi.i18n.Messages messages() {
        org.springframework.context.i18n.LocaleContextHolder.setDefaultLocale(java.util.Locale.FRENCH);
        org.springframework.context.support.ReloadableResourceBundleMessageSource s =
                new org.springframework.context.support.ReloadableResourceBundleMessageSource();
        s.setBasename("classpath:/messages");
        s.setDefaultEncoding("UTF-8");
        s.setFallbackToSystemLocale(false);
        return new org.solohotseApi.i18n.Messages(s);
    }
}
