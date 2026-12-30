package org.solohotseApi.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Gestionnaire des erreurs de parsing de corps JSON.
 *
 * <p>Sécurité : le message technique (cause Jackson détaillée) ne retourne
 * pas au client ; il est logué côté serveur. Le client reçoit un message
 * de contrat stable.</p>
 */
@Slf4j
@RestControllerAdvice
public class DebugAdvice {

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<String> handle(HttpMessageNotReadableException ex) {
        log.debug("Corps requête JSON invalide", ex);
        return ResponseEntity.badRequest().body("Corps de requête invalide");
    }
}
