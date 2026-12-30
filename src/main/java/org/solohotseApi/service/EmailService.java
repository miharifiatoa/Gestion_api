package org.solohotseApi.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

/**
 * Envoi DIRECT, sans stockage : à utiliser pour tout contenu secret
 * (code de connexion, lien de réinitialisation). Les autres messages passent par MailService (file).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    /** ObjectProvider : l'application démarre même sans spring.mail.host */
    private final ObjectProvider<JavaMailSender> senderProvider;

    @Value("${app.mail.from:SOLOHOTSE <no-reply@localhost>}")
    private String from;

    public void envoyer(String to, String sujet, String html) throws MessagingException {
        JavaMailSender sender = senderProvider.getIfAvailable();
        if (sender == null) {
            log.warn("SMTP non configuré (spring.mail.host) : email '{}' à {} non envoyé", sujet, to);
            return;
        }
        MimeMessage m = sender.createMimeMessage();
        MimeMessageHelper h = new MimeMessageHelper(m, true, "UTF-8");
        h.setFrom(from);
        h.setTo(to);
        h.setSubject(sujet);
        h.setText(html.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim(), html);
        sender.send(m);
    }

    @Async
    public void envoyerAsync(String to, String sujet, String html) {
        envoyerAvecReprise(to, sujet, html);
    }

    /** Code de connexion. @Async directement ici : un appel interne à envoyerAsync ne passerait pas par le proxy. */
    @Async
    public void envoyerOtp(String to, String nom, String code) {
        String salut = (nom == null || nom.isBlank()) ? "Bonjour," : "Bonjour " + HtmlUtils.htmlEscape(nom) + ",";
        String html = """
            <div style="font-family:Arial,sans-serif;max-width:480px;margin:auto;padding:24px">
              <p style="font-size:12px;letter-spacing:2px;color:#71717a;margin:0 0 8px">SOLOHOTSE</p>
              <p>%s</p>
              <p>Voici votre code de connexion :</p>
              <p style="font-size:32px;letter-spacing:8px;font-weight:bold;margin:16px 0">%s</p>
              <p>Il est valable 10 minutes. Si vous n'êtes pas à l'origine de cette demande, ignorez ce message.</p>
            </div>""".formatted(salut, HtmlUtils.htmlEscape(code));
        envoyerAvecReprise(to, "Votre code SOLOHOTSE : " + code, html);
    }

    private void envoyerAvecReprise(String to, String sujet, String html) {
        for (int i = 1; i <= 2; i++) {
            try { envoyer(to, sujet, html); return; }
            catch (Exception e) { log.warn("Envoi email échoué (essai {}/2) vers {} : {}", i, to, e.getMessage()); }
        }
    }
}