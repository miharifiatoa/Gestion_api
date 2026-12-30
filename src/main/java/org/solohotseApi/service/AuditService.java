package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.JournalAudit;
import org.solohotseApi.repository.JournalAuditRepository;
import org.solohotseApi.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuditService {
    private final JournalAuditRepository repo;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(String action, String entite, Long idEntite, String details) {
        repo.save(JournalAudit.builder()
                .acteur(SecurityUtils.currentUsername())
                .action(action).entite(entite).idEntite(idEntite).details(details).build());
    }
}