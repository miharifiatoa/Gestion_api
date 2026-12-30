package org.solohotseApi.repository;

import org.solohotseApi.entity.OtpConnexion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface OtpRepository extends JpaRepository<OtpConnexion, Long> {

    /* ═══════════════════════════ Recherche du code actif ═══════════════════════════ */

    /** Code non utilisé, non expiré, le plus récent pour cet email. */
    Optional<OtpConnexion> findFirstByEmailAndUtiliseFalseAndExpireLeAfterOrderByCreeLeDesc(
            String email,
            LocalDateTime now
    );

    /* ═══════════════════════════ Rate limiting ═══════════════════════════ */

    /** Nombre de demandes pour cet email depuis {@code t}. */
    long countByEmailAndCreeLeAfter(String email, LocalDateTime t);

    /** Nombre de demandes depuis cette IP hashée depuis {@code t}. */
    long countByIpHashAndCreeLeAfter(String ipHash, LocalDateTime t);

    /* ═══════════════════════════ Révoquer l'ancien code ═══════════════════════════ */

    /**
     * Révoque tous les codes encore actifs pour un email
     * (avant d'en émettre un nouveau).
     */
    @Modifying
    @Query("""
            UPDATE OtpConnexion o
               SET o.utilise = true, o.expireLe = :now
             WHERE o.email = :email
               AND o.utilise = false
               AND o.expireLe > :now
            """)
    int revoquerActifsParEmail(@Param("email") String email, @Param("now") LocalDateTime now);

    /* ═══════════════════════════ Nettoyage ═══════════════════════════ */

    /**
     * Supprime tous les codes expirés depuis plus de {@code seuil}.
     * À appeler via un {@code @Scheduled} (ex. une fois par jour).
     */
    @Modifying
    @Query("DELETE FROM OtpConnexion o WHERE o.expireLe < :seuil")
    int supprimerExpiresAvant(@Param("seuil") LocalDateTime seuil);

    /* ═══════════════════════════ Comptages pour diagnostic ═══════════════════════════ */

    long countByUtiliseTrue();

    long countByExpireLeBefore(LocalDateTime t);
}