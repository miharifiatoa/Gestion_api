package org.solohotseApi.event;

/**
 * Événement publié lorsqu'un utilisateur demande la réinitialisation de son mot de passe.
 *
 * <p><b>Déclenché par :</b> {@code AuthController.forgotPassword()} (endpoint
 * {@code POST /api/auth/forgot-password}).</p>
 *
 * <p><b>Consommé par :</b> {@link MailListeners#onResetDemande(ResetDemandeEvent)}
 * qui enfile un email contenant le lien de réinitialisation
 * {@code {app.front-url}/reset-password?token=<raw>}.</p>
 *
 * <p><b>Sécurité :</b> le token en clair n'est <b>jamais</b> stocké ni retourné au client.
 * Seul son hash SHA-256 est persisté (voir {@code PasswordResetToken}).
 * L'événement porte le token en clair pour permettre l'envoi par email,
 * mais il est consommé immédiatement par le listener et n'est jamais loggué.</p>
 *
 * @param idActeur identifiant de l'acteur concerné
 * @param token    token de réinitialisation en clair (à envoyer par email)
 */
public record ResetDemandeEvent(Long idActeur, String token) {}