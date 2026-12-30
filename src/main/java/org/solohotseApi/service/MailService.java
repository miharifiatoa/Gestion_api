package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.HtmlUtils;

import java.util.Set;

/**
 * Façade : tous les envois d'email passent par {@link EmailOutboxService}.
 * Le {@link JavaMailSender} est conservé pour un envoi synchrone exceptionnel
 * (ex. test SMTP), mais le flux normal est asynchrone via la file.
 */

@Service
@RequiredArgsConstructor
public class MailService {

    private final EmailOutboxService outbox;

    private static final Set<String> VARIANTES_PUBLIQUES = Set.of("APERCU", "MINIATURE", "COUVERTURE");
    /** Enfile un email (asynchrone, persistant, retry automatique). */
    public void enfiler(String to, String sujet, String html) {
        outbox.enqueue(to, sujet, html);
    }

    /** Alias rétro-compatible pour les anciens appels. */
    public void envoyerAsync(String to, String sujet, String html) {
        enfiler(to, sujet, html);
    }

    /** Email du code de connexion. Ordre des paramètres à aligner sur l'appel de OtpConnexionService. */
    public void envoyerOtp(String to, String nom, String code) {
        String salut = (nom == null || nom.isBlank()) ? "Bonjour," : "Bonjour " + HtmlUtils.htmlEscape(nom) + ",";
        String c = HtmlUtils.htmlEscape(code);
        String html = """
        <div style="font-family:Arial,sans-serif;max-width:480px;margin:auto;padding:24px">
          <p style="font-size:12px;letter-spacing:2px;color:#71717a;margin:0 0 8px">SOLOHOTSE</p>
          <p>%s</p>
          <p>Voici votre code de connexion :</p>
          <p style="font-size:32px;letter-spacing:8px;font-weight:bold;margin:16px 0">%s</p>
          <p>Il est valable 10 minutes. Si vous n'êtes pas à l'origine de cette demande, ignorez ce message.</p>
        </div>""".formatted(salut, c);
        envoyerAsync(to, "Votre code SOLOHOTSE : " + code, html);
    }


}