package org.solohotseApi.repository;

import jakarta.persistence.LockModeType;
import org.solohotseApi.entity.Commande;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface CommandeRepository extends JpaRepository<Commande, Long> {
    List<Commande> findByActeurOrderByCreeLeDesc(String acteur);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Commande c where c.idCommande = :id")
    Optional<Commande> findForUpdate(@Param("id") Long id);

    @Query("select c from Commande c where c.statut = 'EN_ATTENTE_PAIEMENT' and c.creeLe < :t")
    List<Commande> findPayablesCreeesAvant(@Param("t") LocalDateTime t);
}