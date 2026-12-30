package org.solohotseApi.audit;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;
import org.hibernate.Hibernate;
import org.solohotseApi.entity.AuditAction;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Set;

/**
 * CREATE / UPDATE / DELETE automatiques pour TOUTES les entités
 * (enregistré globalement via META-INF/orm.xml). Journalise après COMMIT uniquement.
 */
@Component
public class AuditEntityListener {

    private static final Set<String> EXCLUS = Set.of(
            "JournalAudit", "Notification", "NotificationLecture", "PasswordResetToken");

    private final AuditTrailService auditService;
    private final EntityManagerFactory emf;

    public AuditEntityListener(@Lazy AuditTrailService auditService, @Lazy EntityManagerFactory emf) {
        this.auditService = auditService;
        this.emf = emf;
    }

    @PostPersist public void apresCreation(Object e)     { trace(AuditAction.CREATE, e); }
    @PostUpdate  public void apresModification(Object e) { trace(AuditAction.UPDATE, e); }
    @PostRemove  public void apresSuppression(Object e)  { trace(AuditAction.DELETE, e); }

    private void trace(AuditAction action, Object entity) {
        String type = Hibernate.getClass(entity).getSimpleName();
        if (EXCLUS.contains(type)) return;
        Object id = emf.getPersistenceUnitUtil().getIdentifier(entity);

        String entite = AuditTrailService.nomEntite(type);
        Runnable r = () -> auditService.log(action, entite, id, null, true);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { r.run(); }
            });
        } else {
            r.run();
        }
    }
}