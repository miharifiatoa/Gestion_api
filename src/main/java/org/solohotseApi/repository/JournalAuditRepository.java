package org.solohotseApi.repository;

import org.solohotseApi.entity.JournalAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface JournalAuditRepository
        extends JpaRepository<JournalAudit, Long>, JpaSpecificationExecutor<JournalAudit> {}
