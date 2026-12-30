package org.solohotseApi.repository;

import org.solohotseApi.entity.MediaTraitement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MediaTraitementRepository extends JpaRepository<MediaTraitement, Long> {
    /** Consommation concurrente : SELECT ... FOR UPDATE SKIP LOCKED */
    @Query(value = """
        SELECT * FROM media_traitement
        WHERE statut = 'PENDING'
        ORDER BY cree_le ASC
        LIMIT :limit
        FOR UPDATE SKIP LOCKED
    """, nativeQuery = true)
    List<MediaTraitement> lockPending(@Param("limit") int limit);

    long countByIdMediaAndStatutIn(Long idMedia, List<String> pending);
}
