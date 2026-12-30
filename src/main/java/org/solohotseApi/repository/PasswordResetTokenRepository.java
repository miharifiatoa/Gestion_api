package org.solohotseApi.repository;

import org.solohotseApi.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findByToken(String token);

    // Nettoyage automatique des tokens expirés (à appeler par un @Scheduled)
    void deleteByExpiryDateBefore(java.time.LocalDateTime date);

    /** Nombre de tokens non utilisés encore valides pour un acteur (limitation anti-brute-force). */
    long countByActeur_IdActeurAndUsedFalseAndExpiryDateAfter(Long idActeur, LocalDateTime after);

    /**
     * Invalide tous les tokens de reset non utilisés d'un acteur :
     * appelé à chaque nouvelle demande (seul le dernier lien reste valable)
     * et après une réinitialisation réussie (les liens plus anciens meurent).
     */
    @Modifying
    @Query("UPDATE PasswordResetToken t SET t.used = true WHERE t.acteur.idActeur = :idActeur AND t.used = false")
    int invaliderTousNonUtilises(@Param("idActeur") Long idActeur);
}