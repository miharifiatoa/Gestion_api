package org.solohotseApi.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.entity.Commande;
import org.solohotseApi.entity.CommandeLigne;
import org.solohotseApi.entity.Licence;
import org.solohotseApi.entity.Panier;
import org.solohotseApi.entity.PanierLigne;
import org.solohotseApi.event.PaiementEvents;
import org.solohotseApi.repository.CommandeLigneRepository;
import org.solohotseApi.repository.CommandeRepository;
import org.solohotseApi.repository.PanierRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Passage de commande :
 * <ul>
 *   <li>le prix figé dans le panier N'EST PAS une source de vérité : chaque
 *       ligne est revalidée via {@code TarifService.calculer} (vente, licence,
 *       consentement) et le prix appliqué est celui recalculé ;</li>
 *   <li>total = Σ prix revalidé × quantité, une seule devise ;</li>
 *   <li>une ligne non vendable échoue la commande (aucune sauvegarde) ;</li>
 *   <li>confirmation de paiement idempotente.</li>
 * </ul>
 */
class CommandeServicePassageTest {

    private final PanierRepository panierRepo = mock(PanierRepository.class);
    private final CommandeRepository commandeRepo = mock(CommandeRepository.class);
    private final CommandeLigneRepository ligneRepo = mock(CommandeLigneRepository.class);
    private final TarifService tarifService = mock(TarifService.class);
    private final org.solohotseApi.audit.AuditTrailService audit = mock(org.solohotseApi.audit.AuditTrailService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

    private final CommandeService service = new CommandeService(
            panierRepo, commandeRepo, ligneRepo, tarifService, audit, events);

    @BeforeEach
    void authentifie() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("1", null, List.of()));
    }

    @AfterEach
    void nettoie() {
        SecurityContextHolder.clearContext();
    }

    private Panier panierDeuxLignes() {
        PanierLigne l1 = PanierLigne.builder()
                .idMedia(1L)
                .licence(Licence.builder().code("WEB").build())
                .quantite(1)
                .prixUnitaire(new BigDecimal("10.00"))    // figé à l'ajout
                .devise("EUR")
                .build();
        PanierLigne l2 = PanierLigne.builder()
                .idMedia(2L)
                .licence(Licence.builder().code("IMPRESSION").build())
                .quantite(1)
                .prixUnitaire(new BigDecimal("5.00"))     // figé à l'ajout
                .devise("EUR")
                .build();
        Panier p = Panier.builder().idPanier(9L).idActeur(1L).build();
        p.getLignes().add(l1);
        p.getLignes().add(l2);
        return p;
    }

    private void prixRevalides() {
        // Les prix ont CHANGÉ depuis l'ajout au panier (12 et 6 au lieu de 10 et 5)
        when(tarifService.calculer(1L, "WEB")).thenReturn(
                new TarifService.Prix(new BigDecimal("12.00"), "EUR", "WEB"));
        when(tarifService.calculer(2L, "IMPRESSION")).thenReturn(
                new TarifService.Prix(new BigDecimal("6.00"), "EUR", "IMPRESSION"));
    }

    @Test
    void passer_revalideLesPrixEtCalculeLeTotal() {
        when(panierRepo.findByIdActeur(1L)).thenReturn(Optional.of(panierDeuxLignes()));
        prixRevalides();
        when(commandeRepo.save(any(Commande.class))).thenAnswer(inv -> {
            Commande c = inv.getArgument(0);
            c.setIdCommande(100L);
            return c;
        });

        Commande c = service.passer();

        assertThat(c.getStatut()).isEqualTo("EN_ATTENTE_PAIEMENT");
        assertThat(c.getTotal()).isEqualByComparingTo("18.00");     // 12 + 6 revalidés, PAS 10 + 5
        assertThat(c.getDevise()).isEqualTo("EUR");
        assertThat(c.getIdActeur()).isEqualTo(1L);
        assertThat(c.getLignes()).hasSize(2);
        assertThat(c.getLignes().get(0).getPrixApplique()).isEqualByComparingTo("12.00");
        assertThat(c.getLignes().get(0).getLicence()).isEqualTo("WEB");
        assertThat(c.getLignes().get(1).getPrixApplique()).isEqualByComparingTo("6.00");
        assertThat(c.getLignes().get(1).getLicence()).isEqualTo("IMPRESSION");
    }

    @Test
    void passer_verifieChaqueLigneAupresDuTarifService() {
        when(panierRepo.findByIdActeur(1L)).thenReturn(Optional.of(panierDeuxLignes()));
        prixRevalides();
        when(commandeRepo.save(any(Commande.class))).thenAnswer(inv -> inv.getArgument(0));

        service.passer();

        verify(tarifService).calculer(1L, "WEB");
        verify(tarifService).calculer(2L, "IMPRESSION");
    }

    @Test
    void passer_ligneNonVendable_echoueSansSauvegarde() {
        when(panierRepo.findByIdActeur(1L)).thenReturn(Optional.of(panierDeuxLignes()));
        when(tarifService.calculer(1L, "WEB")).thenReturn(
                new TarifService.Prix(new BigDecimal("12.00"), "EUR", "WEB"));
        // Le média 2 a été retiré de la vente depuis l'ajout au panier
        when(tarifService.calculer(2L, "IMPRESSION"))
                .thenThrow(new IllegalStateException("Média retiré de la vente"));

        assertThatThrownBy(() -> service.passer())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("retiré de la vente");

        verify(commandeRepo, never()).save(any(Commande.class));
        // Le panier n'est PAS vidé : l'acheteur peut corriger sa sélection
        verify(panierRepo, never()).save(any());
    }

    @Test
    void passer_panierVide_refuse() {
        when(panierRepo.findByIdActeur(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.passer())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Panier vide");
    }

    @Test
    void passer_sansLicenceUtiliseLaLicenceParDefaut() {
        PanierLigne l = PanierLigne.builder()
                .idMedia(1L)
                .licence(null)                    // ligne ancienne sans licence
                .quantite(1)
                .prixUnitaire(new BigDecimal("10.00"))
                .devise("EUR")
                .build();
        Panier p = Panier.builder().idPanier(9L).idActeur(1L).build();
        p.getLignes().add(l);
        when(panierRepo.findByIdActeur(1L)).thenReturn(Optional.of(p));
        when(tarifService.calculer(1L, "WEB")).thenReturn(
                new TarifService.Prix(new BigDecimal("12.00"), "EUR", "WEB"));
        when(commandeRepo.save(any(Commande.class))).thenAnswer(inv -> inv.getArgument(0));

        Commande c = service.passer();

        verify(tarifService).calculer(1L, "WEB");       // fallback "WEB"
        assertThat(c.getLignes().get(0).getLicence()).isEqualTo("WEB");
    }

    @Test
    void mesCommandes_chargeLesLignesEnUneSeuleRequete() {
        Commande c = Commande.builder()
                .idCommande(100L).acteur("1").statut("EN_ATTENTE_PAIEMENT")
                .total(new BigDecimal("18.00")).devise("EUR")
                .build();
        when(commandeRepo.findByActeurAvecLignes("1")).thenReturn(List.of(c));

        List<Commande> r = service.mesCommandes();

        assertThat(r).hasSize(1);
        // Join fetch : plus de N+1 (l'ancien code réinitialisait chaque liste paresseuse)
        verify(commandeRepo).findByActeurAvecLignes("1");
        verify(commandeRepo, never()).findByActeurOrderByCreeLeDesc(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void confirmerPaiement_passeLaCommandeEnPayeeEtPublieLEvenement() {
        Commande c = Commande.builder()
                .idCommande(100L).acteur("1").statut("EN_ATTENTE_PAIEMENT")
                .total(new BigDecimal("18.00")).devise("EUR")
                .build();
        when(commandeRepo.findById(100L)).thenReturn(Optional.of(c));

        Commande r = service.confirmerPaiement(100L, "REF-1");

        assertThat(r.getStatut()).isEqualTo("PAYEE");
        assertThat(r.getReferencePaiement()).isEqualTo("REF-1");
        assertThat(r.getPayeLe()).isNotNull();
        verify(events).publishEvent(any(PaiementEvents.CommandePayee.class));
    }

    @Test
    void confirmerPaiement_estIdempotent() {
        Commande c = Commande.builder()
                .idCommande(100L).acteur("1").statut("PAYEE")
                .total(new BigDecimal("18.00")).devise("EUR")
                .payeLe(java.time.LocalDateTime.now())
                .referencePaiement("REF-1")
                .build();
        when(commandeRepo.findById(100L)).thenReturn(Optional.of(c));

        Commande r = service.confirmerPaiement(100L, "REF-1-bis");

        assertThat(r.getStatut()).isEqualTo("PAYEE");
        assertThat(r.getReferencePaiement()).isEqualTo("REF-1");   // inchangé
        verify(events, never()).publishEvent(any());
        verify(commandeRepo, never()).save(any(Commande.class));
    }

    @Test
    void confirmerPaiement_commandeInconnue_refuse() {
        when(commandeRepo.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.confirmerPaiement(404L, "REF"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("introuvable");
    }

    @Test
    void peutAccederOriginal_passeParLHistoriqueDAchat() {
        when(ligneRepo.aAchete("1", 5L)).thenReturn(true);

        assertThat(service.peutAccederOriginal(5L, "1")).isTrue();
        assertThat(service.peutAccederOriginal(5L, null)).isFalse();
    }
}
