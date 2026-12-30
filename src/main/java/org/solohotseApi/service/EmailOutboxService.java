package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.solohotseApi.entity.EmailOutbox;
import org.solohotseApi.repository.EmailOutboxRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailOutboxService {

    private final EmailOutboxRepository repo;
    private final JavaMailSender mailSender;

    @Value("${app.mail.from:SOLOHOTSE <no-reply@solohotse.mg>}")
    private String from;

    @Value("${app.mail.enabled:true}")
    private boolean mailEnabled;

    @Transactional
    public EmailOutbox enqueue(String destinataire, String sujet, String corps) {
        EmailOutbox email = EmailOutbox.builder()
                .destinataire(destinataire)
                .sujet(tronquer(sujet, 500))
                .corps(corps)
                .build();
        EmailOutbox saved = repo.save(email);
        log.debug("Email enfilé #{} pour {}", saved.getId(), destinataire);
        return saved;
    }

    @Scheduled(fixedDelay = 30_000)
    @Transactional
    public void drain() {
        List<EmailOutbox> batch = repo.lockPending(5);
        if (batch.isEmpty()) return;

        log.info("Email worker : {} email(s) à traiter", batch.size());

        for (EmailOutbox email : batch) {
            try {
                envoyer(email);
                email.marquerEnvoye();
                log.info("Email #{} envoyé à {}", email.getId(), email.getDestinataire());
            } catch (Exception e) {
                email.marquerEchec(e.getMessage());
                log.warn("Email #{} échec (tentative {}/{}): {}",
                        email.getId(), email.getTentatives(), EmailOutbox.MAX_TENTATIVES, e.getMessage());
            } finally {
                repo.save(email);
            }
        }
    }

    private void envoyer(EmailOutbox email) {
        if (!mailEnabled) {
            log.debug("SMTP désactivé : email #{} marqué SENT (simulation)", email.getId());
            return;
        }
        SimpleMailMessage msg = new SimpleMailMessage();
        msg.setFrom(from);
        msg.setTo(email.getDestinataire());
        msg.setSubject(email.getSujet());
        msg.setText(email.getCorps());
        mailSender.send(msg);
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void nettoyerEnvoyes() {
        int n = repo.supprimerEnvoyesAvant(LocalDateTime.now().minusDays(30));
        if (n > 0) log.info("Email outbox : {} email(s) SENT supprimé(s)", n);
    }

    @Scheduled(cron = "0 0 3 1 * *")
    @Transactional
    public void nettoyerEchecs() {
        int n = repo.supprimerEchecsAvant(LocalDateTime.now().minusDays(90));
        if (n > 0) log.info("Email outbox : {} email(s) FAILED supprimé(s)", n);
    }

    private static String tronquer(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }
}