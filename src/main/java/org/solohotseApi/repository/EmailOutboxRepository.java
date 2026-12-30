package org.solohotseApi.repository;

import org.solohotseApi.entity.EmailOutbox;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface EmailOutboxRepository extends JpaRepository<EmailOutbox, Long> {

    @Query(value = """
        SELECT * FROM email_outbox
        WHERE statut = 'PENDING' AND prochain_essai <= now()
        ORDER BY cree_le
        LIMIT :limit
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<EmailOutbox> lockPending(@Param("limit") int limit);

    long countByStatut(String statut);

    default long countEchecs() { return countByStatut(EmailOutbox.STATUT_FAILED); }
    default long countEnvoyes() { return countByStatut(EmailOutbox.STATUT_SENT); }

    @Query("""
        SELECT e FROM EmailOutbox e
        WHERE e.statut = 'FAILED'
        ORDER BY e.creeLe DESC
        """)
    List<EmailOutbox> findDerniersEchecs(@Param("limit") int limit);

    @Modifying
    @Query("DELETE FROM EmailOutbox e WHERE e.statut = 'SENT' AND e.envoyeLe < :seuil")
    int supprimerEnvoyesAvant(@Param("seuil") LocalDateTime seuil);

    @Modifying
    @Query("DELETE FROM EmailOutbox e WHERE e.statut = 'FAILED' AND e.creeLe < :seuil")
    int supprimerEchecsAvant(@Param("seuil") LocalDateTime seuil);

    @Modifying
    @Query("""
        UPDATE EmailOutbox e
        SET e.statut = 'PENDING',
            e.tentatives = 0,
            e.prochainEssai = :now,
            e.erreur = NULL
        WHERE e.id = :id AND e.statut = 'FAILED'
        """)
    int retenterManuellement(@Param("id") Long id, @Param("now") LocalDateTime now);
}