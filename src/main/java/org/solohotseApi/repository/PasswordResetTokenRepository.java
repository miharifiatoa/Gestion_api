package org.solohotseApi.repository;

import org.solohotseApi.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findByToken(String token);

    // Nettoyage automatique des tokens expirés (à appeler par un @Scheduled)
    void deleteByExpiryDateBefore(java.time.LocalDateTime date);
}