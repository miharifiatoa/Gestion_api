package org.solohotseApi.repository;

import org.solohotseApi.entity.CommandeLigne;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CommandeLigneRepository extends JpaRepository<CommandeLigne, Long> {
    @Query("select count(l) > 0 from CommandeLigne l where l.idMedia = :idMedia " +
            "and l.commande.acteur = :acteur and l.commande.statut = 'PAYEE'")
    boolean aAchete(@Param("acteur") String acteur, @Param("idMedia") Long idMedia);

    @Query("select l.licence from CommandeLigne l where l.idMedia = :idMedia "
            + "and l.commande.idActeur = :idActeur and l.commande.statut = 'PAYEE'")
    List<String> licencesPayees(@Param("idActeur") Long idActeur, @Param("idMedia") Long idMedia);

    /**
     * Retourne le code de licence de la ligne d'une commande PAYEE
     * pour cet acteur et ce média.
     */
    @Query("""
        SELECT cl.licence FROM CommandeLigne cl
          JOIN cl.commande c
         WHERE c.idActeur = :idActeur
           AND cl.idMedia = :idMedia
           AND c.statut = 'PAYEE'
         ORDER BY c.payeLe DESC
        """)
    Optional<String> licencePayee(
            @Param("idActeur") Long idActeur,
            @Param("idMedia") Long idMedia
    );
}