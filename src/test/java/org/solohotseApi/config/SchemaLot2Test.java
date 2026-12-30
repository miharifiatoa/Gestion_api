package org.solohotseApi.config;

import jakarta.persistence.Index;
import jakarta.persistence.Table;
import org.junit.jupiter.api.Test;
import org.solohotseApi.entity.CommandeLigne;
import org.solohotseApi.entity.MediaTraitement;
import org.solohotseApi.entity.Paiement;
import org.solohotseApi.entity.Panier;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Index justifiés présents sur les entités (le niveau SQL est garanti par les
 * migrations V20250101/V20250102 sur les bases existantes) :
 * <ul>
 *   <li>{@code paiement (statut, fournisseur, cree_le)} : rapprochement
 *       programmé (lockCartesEnAttente / lockPaypalEnAttente) + liste admin ;</li>
 *   <li>{@code media_traitement (id_media, statut)} : finalizeIfDone compte par
 *       média à chaque fin de tâche ;</li>
 *   <li>{@code media_traitement (statut, cree_le)} : réservation lockPending ;</li>
 *   <li>{@code commande_ligne (id_media)} : aAchete (droit de téléchargement) ;</li>
 *   <li>{@code panier} : unicité par acteur (index unique id_acteur).</li>
 * </ul>
 */
class SchemaLot2Test {

    private static List<String> colonnes(Class<?> entite) {
        Table t = entite.getAnnotation(Table.class);
        assertThat(t).as("@Table sur " + entite.getSimpleName()).isNotNull();
        return Arrays.stream(t.indexes()).map(Index::columnList).toList();
    }

    @Test
    void paiement_indexRapprochement() {
        assertThat(colonnes(Paiement.class)).contains("statut, fournisseur, cree_le");
        assertThat(colonnes(Paiement.class)).contains("id_commande");
    }

    @Test
    void mediaTraitement_indexesReservationEtFinalisation() {
        assertThat(colonnes(MediaTraitement.class)).contains("statut, creeLe");
        assertThat(colonnes(MediaTraitement.class)).contains("idMedia, statut");
    }

    @Test
    void commandeLigne_indexDroitDeTelechargement() {
        assertThat(colonnes(CommandeLigne.class)).contains("idMedia");
    }

    @Test
    void panier_uniciteParActeur() {
        Table t = Panier.class.getAnnotation(Table.class);
        assertThat(Arrays.stream(t.uniqueConstraints())
                .anyMatch(u -> Arrays.asList(u.columnNames()).contains("id_acteur"))).isTrue();
    }
}
