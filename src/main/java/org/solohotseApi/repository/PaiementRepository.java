package org.solohotseApi.repository;

import jakarta.persistence.LockModeType;
import org.solohotseApi.entity.Paiement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaiementRepository extends JpaRepository<Paiement, Long> {

    Optional<Paiement> findByIdCommandeAndIdempotencyKey(Long idCommande, String idempotencyKey);

    Optional<Paiement> findFirstByIdCommandeOrderByCreeLeDesc(Long idCommande);

    /** Reprise d'un paiement deja initie (rechargement de page) : evite un doublon chez PRIPEO */
    Optional<Paiement> findFirstByIdCommandeAndFournisseurAndStatutAndCreeLeAfterOrderByCreeLeDesc(
            Long idCommande, Paiement.Fournisseur fournisseur, Paiement.Statut statut, LocalDateTime apres);

    List<Paiement> findByIdCommandeAndStatutIn(Long idCommande, Collection<Paiement.Statut> statuts);

    Page<Paiement> findByStatut(Paiement.Statut statut, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Paiement p where p.idPaiement = :id")
    Optional<Paiement> findForUpdate(@Param("id") Long id);

    /** Rapprochement : cartes en attente, sans bloquer les autres instances */
    @Query(value = """
        SELECT * FROM paiement
        WHERE statut = 'EN_ATTENTE' AND fournisseur = 'CARTE' AND cree_le > :depuis
        ORDER BY cree_le
        LIMIT 10
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<Paiement> lockCartesEnAttente(@Param("depuis") LocalDateTime depuis);

    /** Rapprochement PayPal : paiements en attente dont la capture a pu aboutir chez PRIPEO */
    @Query(value = """
        SELECT * FROM paiement
        WHERE statut = 'EN_ATTENTE' AND fournisseur = 'PAYPAL' AND ref_transaction IS NOT NULL
          AND cree_le > :depuis
        ORDER BY cree_le
        LIMIT 10
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<Paiement> lockPaypalEnAttente(@Param("depuis") LocalDateTime depuis);
}