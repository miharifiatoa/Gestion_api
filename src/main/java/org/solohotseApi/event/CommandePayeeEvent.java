package org.solohotseApi.event;

/**
 * Événement publié après le passage d'une commande au statut {@code PAYEE}.
 *
 * <p><b>Déclenché par :</b> {@code PaiementService.finaliser()} (carte ou PayPal).</p>
 *
 * <p><b>Consommé par :</b> {@link MailListeners#onCommandePayee(CommandePayeeEvent)}
 * qui enfile un email de confirmation via {@code EmailOutboxService}.</p>
 *
 * <p><b>Phase :</b> {@code TransactionPhase.AFTER_COMMIT} — l'email n'est envoyé
 * que si la transaction de paiement réussit.</p>
 *
 * @param idCommande identifiant de la commande concernée
 */
public record CommandePayeeEvent(Long idCommande) {}