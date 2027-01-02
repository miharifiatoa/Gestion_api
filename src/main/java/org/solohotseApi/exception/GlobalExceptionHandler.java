package org.solohotseApi.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * Gestionnaire global des exceptions.
 *
 * <p>Sécurité : les détails techniques (message brut, stacktrace) ne sont jamais
 * renvoyés au client. Ils sont logués côté serveur uniquement. Les réponses
 * gardent le format de contrat {@code {message}} attendu par la SPA.</p>
 */
@Slf4j
@lombok.RequiredArgsConstructor
@ControllerAdvice
public class GlobalExceptionHandler {

    private final org.solohotseApi.i18n.Messages messages;

    // 1. IMPORTANT: Laisse passer Swagger et les ressources statiques
    @ExceptionHandler(NoResourceFoundException.class)
    public void handleNoResource(NoResourceFoundException ex) throws NoResourceFoundException {
        throw ex; // Ne pas transformer en 500, laisser Spring Boot gérer
    }

    // 2. Pour les 404 métier
    @ExceptionHandler(jakarta.persistence.EntityNotFoundException.class)
    public ResponseEntity<?> handleNotFound(jakarta.persistence.EntityNotFoundException ex) {
        log.debug("Métier : ressource absente", ex);
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                "timestamp", LocalDateTime.now().toString(),
                "status", 404,
                "message", messages.t("erreur.introuvable")
        ));
    }

    // 2bis. Accès refusé (garde-fous de périmètre scope.require* / @PreAuthorize)
    // → 403 cohérent avec le refus au niveau du filtre HTTP. Sans ce handler,
    // l'Exception.class générique transformerait le refus en 500.
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<?> handleAccessDenied(org.springframework.security.access.AccessDeniedException ex) {
        log.debug("Accès refusé : {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", messages.t("erreur.acces.refuse")));
    }

    // 2ter. ResponseStatusException : le statut VOULU par le code (404, 409, 422,
    // 429, 502…) doit arriver au client — sans ce handler, le catch-all
    // Exception.class renvoyait un 500 générique qui masquait la cause.
    // F-10 : les erreurs métier de service (entrées invalides / état incompatible)
    // ne doivent plus fuir en 500 générique. Le message des services est déjà i18n ;
    // un message vide retombe sur la clé générique (jamais de détail technique).
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> handleBadArgument(IllegalArgumentException ex) {
        String message = ex.getMessage() != null && !ex.getMessage().isBlank()
                ? ex.getMessage() : messages.t("erreur.requete.invalide");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", message));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<?> handleBadState(IllegalStateException ex) {
        String message = ex.getMessage() != null && !ex.getMessage().isBlank()
                ? ex.getMessage() : messages.t("erreur.etat.incompatible");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", message));
    }

    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<?> handleResponseStatus(org.springframework.web.server.ResponseStatusException ex) {
        String message = ex.getReason() != null && !ex.getReason().isBlank()
                ? ex.getReason()
                : messages.t("erreur.requete.refusee");
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", message));
    }

    // 3. Pour tout le reste : 500 générique (les détails restent côté serveur)
    @ExceptionHandler(Exception.class)
    public ResponseEntity<?> handleGlobal(Exception ex) {
        log.error("Erreur interne non prévue", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
                "timestamp", LocalDateTime.now().toString(),
                "status", 500,
                "message", messages.t("erreur.interne")
        ));
    }
}
