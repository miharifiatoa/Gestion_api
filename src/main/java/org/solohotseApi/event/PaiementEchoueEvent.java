package org.solohotseApi.event;

/**
 * Événement publié lorsqu'une tentative de paiement échoue
 * (carte refusée, PayPal annulé, timeout…).
 *
 * <p><b>Déclenché par :</b> {@code PaiementService.verifierCarte()} (statut {@code echoue})
 * et les webhooks fournisseur.</p>
 *
 * <p><b>Consommé par :</b> {@link MailListeners#onPaiementEchoue(PaiementEchoueEvent)}
 * qui notifie le client que le paiement n'a pas abouti.</p>
 *
 * <p><b>Note :</b> la commande reste en {@code EN_ATTENTE_PAIEMENT} — le client peut réessayer.</p>
 *
 * @param idCommande identifiant de la commande concernée
 */
public record PaiementEchoueEvent(Long idCommande) {}