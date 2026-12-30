package org.solohotseApi.repository;

import org.solohotseApi.entity.NiveauLocalisation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface NiveauLocalisationRepository
        extends JpaRepository<NiveauLocalisation, Long>, JpaSpecificationExecutor<NiveauLocalisation> {

    @Query("SELECT DISTINCT nl FROM NiveauLocalisation nl LEFT JOIN FETCH nl.niveauParent")
    List<NiveauLocalisation> findAllWithParent();

    @Query("SELECT nl FROM NiveauLocalisation nl LEFT JOIN FETCH nl.niveauParent WHERE nl.idNiveau = :id")
    Optional<NiveauLocalisation> findByIdWithParent(@Param("id") Long id);

    @Query("SELECT nl FROM NiveauLocalisation nl LEFT JOIN FETCH nl.niveauParent LEFT JOIN FETCH nl.localisations WHERE nl.idNiveau = :id")
    Optional<NiveauLocalisation> findByIdWithLocalisation(@Param("id") Long id);

    List<NiveauLocalisation> findByNomNiveauContainingIgnoreCase(String nom);

    /* ═══════════ NOUVEAU : descente d'arbre via CTE récursive ═══════════ */

    /**
     * Renvoie tous les IDs de niveaux descendant de :rootId (INCLUS).
     * Ex : si rootId = District (ordre 2), renvoie [District, Commune, Fokontany].
     */
    @Query(value = """
            WITH RECURSIVE descendants AS (
                SELECT id_niveau FROM niveau_localisation WHERE id_niveau = :rootId
                UNION ALL
                SELECT n.id_niveau
                FROM niveau_localisation n
                JOIN descendants d ON n.id_niveau_parent = d.id_niveau
            )
            SELECT id_niveau FROM descendants
            """, nativeQuery = true)
    List<Long> findDescendantNiveauIds(@Param("rootId") Long rootId);
}