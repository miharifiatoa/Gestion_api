package org.solohotseApi.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Les erreurs 500 ne doivent pas exposer le message technique (detail) au
 * client ; il reste logué côté serveur. Le format de contrat {message} est
 * conservé.
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(new org.solohotseApi.i18n.Messages(messageSource()));

    private static org.springframework.context.MessageSource messageSource() {
        org.springframework.context.i18n.LocaleContextHolder.setDefaultLocale(java.util.Locale.FRENCH);
        org.springframework.context.support.ReloadableResourceBundleMessageSource s =
                new org.springframework.context.support.ReloadableResourceBundleMessageSource();
        s.setBasename("classpath:/messages");
        s.setDefaultEncoding("UTF-8");
        s.setFallbackToSystemLocale(false);
        s.setDefaultLocale(java.util.Locale.FRENCH);
        return s;
    }

    /** Le contrat {message} est en français : la locale est posée explicitement (JVM du runner = en_US). */
    private static void localeFrancaise() {
        org.springframework.context.i18n.LocaleContextHolder.setLocale(java.util.Locale.FRENCH);
    }

    @Test
    void erreur500_neRevelePasLeMessageTechnique() {
        localeFrancaise();
        Exception ex = new RuntimeException("connexion base de données refusée: jdbc:postgresql://10.0.0.5/admin");
        ResponseEntity<?> resp = handler.handleGlobal(ex);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) resp.getBody();
        assertThat(body.get("message")).isEqualTo("Erreur interne du serveur");
        assertThat(String.valueOf(body.get("message"))).doesNotContain("10.0.0.5").doesNotContain("jdbc");
    }

    @Test
    void erreur404Metier_messageStable() {
        localeFrancaise();
        ResponseEntity<?> resp = handler.handleNotFound(new jakarta.persistence.EntityNotFoundException("Media #42 missing"));
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) resp.getBody();
        assertThat(body.get("message")).isEqualTo("Ressource introuvable");
    }

    @Test
    void responseStatusException_conserveLeStatutVouluEtLeMotif() {
        localeFrancaise();
        // Sans ce handler, le catch-all Exception.class renvoyait un 500 qui
        // masquait le statut voulu (404/409/422/429/502…).
        org.springframework.web.server.ResponseStatusException ex =
                new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.TOO_MANY_REQUESTS,
                        "Quota de téléchargements atteint (60 par heure). Réessayez plus tard.");
        ResponseEntity<?> resp = handler.handleResponseStatus(ex);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) resp.getBody();
        assertThat(body.get("message"))
                .isEqualTo("Quota de téléchargements atteint (60 par heure). Réessayez plus tard.");
    }

    @Test
    void responseStatusException_sansMotif_messageGenerique() {
        localeFrancaise();
        org.springframework.web.server.ResponseStatusException ex =
                new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND);
        ResponseEntity<?> resp = handler.handleResponseStatus(ex);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) resp.getBody();
        assertThat(body.get("message")).isEqualTo("Requête refusée");
    }

    @Test
    void accesRefuse_repond403SansDetailTechnique() {
        localeFrancaise();
        // Un garde-fou de périmètre (scope.require*) ne doit PAS tomber dans le 500 générique
        org.springframework.security.access.AccessDeniedException ex =
                new org.springframework.security.access.AccessDeniedException(
                        "Bénéficiaire hors de votre périmètre (id 42)");
        ResponseEntity<?> resp = handler.handleAccessDenied(ex);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) resp.getBody();
        assertThat(body.get("message")).isEqualTo("Accès refusé");
        assertThat(String.valueOf(body.get("message"))).doesNotContain("42").doesNotContain("périmètre");
    }

    @Test
    void debugAdvice_neRevelePasLaCauseJackson() {
        DebugAdvice advice = new DebugAdvice();
        // Constructore simple : message + request
        org.springframework.http.converter.HttpMessageNotReadableException ex =
                new org.springframework.http.converter.HttpMessageNotReadableException("bad json");
        ResponseEntity<String> resp = advice.handle(ex);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(resp.getBody()).isEqualTo("Corps de requête invalide");
    }

    @Test
    void i18n_localeFrancaise_estLaLangueDuContrat() {
        org.springframework.context.i18n.LocaleContextHolder.setLocale(java.util.Locale.FRENCH);
        try {
            ResponseEntity<?> resp = handler.handleGlobal(new RuntimeException("jdbc://secret"));
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> body = (java.util.Map<String, Object>) resp.getBody();
            assertThat(body.get("message")).isEqualTo("Erreur interne du serveur");
        } finally {
            org.springframework.context.i18n.LocaleContextHolder.resetLocaleContext();
        }
    }

    @Test
    void i18n_localeAnglaise_explicite_seulement() {
        org.springframework.context.i18n.LocaleContextHolder.setLocale(java.util.Locale.ENGLISH);
        try {
            ResponseEntity<?> resp = handler.handleAccessDenied(
                    new org.springframework.security.access.AccessDeniedException("x"));
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> body = (java.util.Map<String, Object>) resp.getBody();
            assertThat(body.get("message")).isEqualTo("Access denied");
        } finally {
            org.springframework.context.i18n.LocaleContextHolder.resetLocaleContext();
        }
    }

    @Test
    void i18n_localeNonTraduite_retombeSurLeFrancaisDuContrat() {
        org.springframework.context.i18n.LocaleContextHolder.setLocale(java.util.Locale.forLanguageTag("mg"));
        try {
            ResponseEntity<?> resp = handler.handleNotFound(
                    new jakarta.persistence.EntityNotFoundException("x"));
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> body = (java.util.Map<String, Object>) resp.getBody();
            assertThat(body.get("message")).isEqualTo("Ressource introuvable");
        } finally {
            org.springframework.context.i18n.LocaleContextHolder.resetLocaleContext();
        }
    }

    @Test
    void argumentInvalideMetier_repond400AvecMessageI18n() {
        localeFrancaise();
        ResponseEntity<?> resp = handler.handleBadArgument(
                new IllegalArgumentException(new org.solohotseApi.i18n.Messages(messageSource()).t("erreur.media.introuvable.id", 7L)));
        assertThat(resp.getStatusCode().value()).isEqualTo(400);
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> body = (java.util.Map<String, Object>) resp.getBody();
        assertThat(body.get("message")).isEqualTo("Média introuvable : 7");
    }

    @Test
    void etatIncompatible_sansMessage_repond409Generique() {
        localeFrancaise();
        ResponseEntity<?> resp = handler.handleBadState(new IllegalStateException(""));
        assertThat(resp.getStatusCode().value()).isEqualTo(409);
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> body = (java.util.Map<String, Object>) resp.getBody();
        assertThat(body.get("message")).isEqualTo("État incompatible avec l'opération");
    }
}
