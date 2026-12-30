package org.solohotseApi.service;

/**
 * Compteur de quota de téléchargements par acteur (fenêtre glissante d'une
 * heure). Deux implémentations sélectionnées par {@code app.telechargement.compteur} :
 * <ul>
 *   <li>{@link MemoireTelechargementCompteur} — {@code memory} (défaut), par instance ;</li>
 *   <li>{@link RedisTelechargementCompteur} — {@code redis}, partagé entre instances.</li>
 * </ul>
 * Le compteur est PUR : il renvoie un booléen et ne construit pas la réponse
 * HTTP (le message 429 internationalisé est posé par TelechargementQuotaService).
 */
public interface TelechargementCompteur {

    /**
     * Réserve un téléchargement pour l'acteur.
     *
     * @return {@code true} si réservé, {@code false} si le plafond est atteint
     *         (l'appelant répondra 429). {@code null} → réservation sans effet.
     */
    boolean essayerReserver(Long idActeur);

    /** Téléchargements restants pour l'acteur dans la fenêtre courante (diagnostic/tests). */
    int restants(Long idActeur);
}
