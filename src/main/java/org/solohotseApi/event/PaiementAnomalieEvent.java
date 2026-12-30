package org.solohotseApi.event;

/**
 * Événement publié lorsqu'une anomalie de paiement nécessite une intervention manuelle.
 *
 * <p><b>Cas détectés :</b></p>
 * <ul>
 *   <li>Écart entre le montant/devise/référence reçu et celui de la commande</li>
 *   <li>Paiement reçu alors que la commande est déjà {@code PAYEE} (double paiement)</li>
 *   <li>Paiement reçu alors que la commande est {@code ANNULEE} (remboursement à prévoir)</li>
 * </ul>
 *
 * <p><b>Consommé par :</b> {@link MailListeners#onPaiementAnomalie(PaiementAnomalieEvent)}
 * qui alerte les administrateurs configurés dans {@code app.mail.admin-alerts}.</p>
 *
 * @param idPaiement identifiant du paiement concerné
 * @param motif      description du problème (affiché dans l'email d'alerte)
 */
public record PaiementAnomalieEvent(Long idPaiement, String motif) {}