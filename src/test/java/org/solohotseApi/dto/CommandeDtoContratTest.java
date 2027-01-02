package org.solohotseApi.dto;

import org.junit.jupiter.api.Test;
import org.solohotseApi.entity.Commande;
import org.solohotseApi.entity.CommandeLigne;
import org.solohotseApi.repository.MediaRepository;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Contrat front des commandes (CONTRAT.md §2) : {@code montantTotal} = Σ
 * ({@code prixUnitaire} × {@code quantite}) sur les lignes exposées par
 * {@link CommandeDto} — c'est la surface lue par le front pour afficher le
 * récapitulatif et vérifier le montant payé.
 *
 * <p>Preuves amont existantes : {@code CommandeService.passer()} calcule
 * {@code total = Σ prix revalidé × quantité} ({@code CommandeServicePassageTest})
 * et le panier ne produit aujourd'hui que des lignes de quantité 1
 * ({@code PanierService.ajouter} fige {@code quantite=1} et refuse le doublon
 * média+licence — aucun endpoint ne modifie la quantité). Le test verrouille
 * l'égalité de bout en bout au point d'entrée DTO.</p>
 */
class CommandeDtoContratTest {

    private Commande commandeDeuxLignes() {
        Commande c = Commande.builder()
                .idCommande(1L)
                .acteur("2")
                .idActeur(2L)
                .statut("PAYEE")
                .total(new BigDecimal("19.50"))     // 12.50 + 7.00
                .devise("EUR")
                .build();
        c.getLignes().add(CommandeLigne.builder()
                .idLigne(11L).idMedia(100L).commande(c)
                .titreSnapshot("Photo A").licence("WEB")
                .prixApplique(new BigDecimal("12.50")).devise("EUR")
                .build());
        c.getLignes().add(CommandeLigne.builder()
                .idLigne(12L).idMedia(101L).commande(c)
                .titreSnapshot("Photo B").licence("PRO")
                .prixApplique(new BigDecimal("7.00")).devise("EUR")
                .build());
        return c;
    }

    private CommandeDto mapper(Commande c) {
        MediaRepository medias = mock(MediaRepository.class);
        when(medias.findById(anyLong())).thenReturn(Optional.empty());
        return CommandeDto.from(c, medias);
    }

    @Test
    void montantTotalEgalSommePrixUnitaireFoisQuantite() {
        CommandeDto dto = mapper(commandeDeuxLignes());

        assertEquals(new BigDecimal("19.50"), dto.montantTotal());
        assertEquals(2, dto.lignes().size());

        BigDecimal somme = dto.lignes().stream()
                .map(l -> l.prixUnitaire().multiply(BigDecimal.valueOf(l.quantite())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(0, dto.montantTotal().compareTo(somme),
                "montantTotal doit égaler Σ (prixUnitaire × quantite)");
    }

    @Test
    void chaqueLigneExposeQuantiteUnEtSonPrixApplique() {
        CommandeDto dto = mapper(commandeDeuxLignes());

        // Invariant actuel : média numérique vendu à l'unité — le DTO reflète
        // la ligne stockée (prixApplique) et une quantité 1 par ligne.
        assertTrue(dto.lignes().stream().allMatch(l -> l.quantite() == 1));
        assertEquals(new BigDecimal("12.50"), dto.lignes().get(0).prixUnitaire());
        assertEquals(new BigDecimal("7.00"), dto.lignes().get(1).prixUnitaire());
    }

    @Test
    void montantTotalResteCoherentAvecLeTotalStocke() {
        // garde-fou : le DTO ne recalcule pas le montant, il expose le total
        // stocké (figé à la commande après revalidation tarifaire).
        Commande c = commandeDeuxLignes();
        CommandeDto dto = mapper(c);

        assertEquals(0, dto.montantTotal().compareTo(c.getTotal()));
    }
}
