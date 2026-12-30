package org.solohotseApi.entity;

import java.util.Set;

/**
 * Constantes de statut pour une commande.
 *
 * <p>Une commande passe par les états suivants :</p>
 * <pre>
 *   EN_ATTENTE_PAIEMENT ──► PAYEE
 *          │
 *          ├──► ANNULEE
 *          └──► REMBOURSEE (uniquement depuis PAYEE)
 * </pre>
 *
 * <p>Classe utilitaire non instanciable, non héritable.</p>
 */
public final class CommandeStatut {

    /* ═══════════════════════════ Constantes ═══════════════════════════ */

    /** Commande créée, en attente de confirmation de paiement. */
    public static final String EN_ATTENTE_PAIEMENT = "EN_ATTENTE_PAIEMENT";

    /** Paiement confirmé, commande validée. */
    public static final String PAYEE = "PAYEE";

    /** Commande annulée (avant ou après paiement selon la politique). */
    public static final String ANNULEE = "ANNULEE";

    /** Commande payée puis remboursée. */
    public static final String REMBOURSEE = "REMBOURSEE";

    /* ═══════════════════════════ Collections ═══════════════════════════ */

    /** Tous les statuts valides. */
    public static final Set<String> ALL = Set.of(
            EN_ATTENTE_PAIEMENT,
            PAYEE,
            ANNULEE,
            REMBOURSEE
    );

    /** Statuts considérés comme « terminaux » (plus de transition attendue). */
    public static final Set<String> TERMINAUX = Set.of(
            PAYEE,
            ANNULEE,
            REMBOURSEE
    );

    /** Statuts pour lesquels l'acteur a effectivement accès aux fichiers originaux. */
    public static final Set<String> DONNANT_ACCES = Set.of(
            PAYEE,
            REMBOURSEE    // souvent conservé même après remboursement (politique à ajuster)
    );

    /* ═══════════════════════════ Constructeur ═══════════════════════════ */

    private CommandeStatut() {
        throw new UnsupportedOperationException("Classe utilitaire : ne pas instancier");
    }

    /* ═══════════════════════════ Helpers ═══════════════════════════ */

    /** True si {@code statut} est une valeur connue. */
    public static boolean isValide(String statut) {
        return statut != null && ALL.contains(statut);
    }

    /** True si {@code statut} est terminal (payée, annulée ou remboursée). */
    public static boolean isTerminal(String statut) {
        return statut != null && TERMINAUX.contains(statut);
    }

    /** True si la commande est payée. */
    public static boolean isPayee(String statut) {
        return PAYEE.equals(statut);
    }

    /** True si la commande est en attente de paiement. */
    public static boolean isEnAttente(String statut) {
        return EN_ATTENTE_PAIEMENT.equals(statut);
    }

    /** True si la commande donne accès aux fichiers originaux. */
    public static boolean donneAcces(String statut) {
        return statut != null && DONNANT_ACCES.contains(statut);
    }

    /**
     * Vérifie qu'une transition est autorisée.
     *
     * <pre>
     *   EN_ATTENTE_PAIEMENT → PAYEE, ANNULEE
     *   PAYEE               → REMBOURSEE
     *   ANNULEE             → (aucune)
     *   REMBOURSEE          → (aucune)
     * </pre>
     */
    public static boolean transitionAutorisee(String from, String to) {
        if (from == null || to == null) return false;
        if (from.equals(to)) return false;   // idempotence gérée par l'appelant
        return switch (from) {
            case EN_ATTENTE_PAIEMENT -> PAYEE.equals(to) || ANNULEE.equals(to);
            case PAYEE -> REMBOURSEE.equals(to);
            case ANNULEE, REMBOURSEE -> false;
            default -> false;
        };
    }

    /** Libellé lisible (français) d'un statut, pour les logs ou l'affichage. */
    public static String libelle(String statut) {
        if (statut == null) return "Inconnu";
        return switch (statut) {
            case EN_ATTENTE_PAIEMENT -> "En attente de paiement";
            case PAYEE -> "Payée";
            case ANNULEE -> "Annulée";
            case REMBOURSEE -> "Remboursée";
            default -> "Inconnu";
        };
    }
}