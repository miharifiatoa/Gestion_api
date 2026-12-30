package org.solohotseApi.audit;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.solohotseApi.entity.JournalAudit;
import org.solohotseApi.repository.JournalAuditRepository;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Écrit dans sa propre transaction, en asynchrone : un échec d'audit ne casse jamais la requête métier. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuditWriter {
    private final JournalAuditRepository repository;

    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void save(JournalAudit entry) {
        try {
            repository.save(entry);
        } catch (Exception e) {
            log.error("Échec écriture journal d'audit : {}", e.getMessage());
        }
    }
}
