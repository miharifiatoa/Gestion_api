package org.solohotseApi.repository;

import org.solohotseApi.entity.Localisation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface LocalisationRepository
        extends JpaRepository<Localisation, Long>, JpaSpecificationExecutor<Localisation> {

    // Niveau + parent chargés : sans le fetch, Jackson sérialise un lazy non initialisé en null
    @Query("SELECT l FROM Localisation l LEFT JOIN FETCH l.niveau LEFT JOIN FETCH l.localisationParent")
    List<Localisation> findAllWithNiveau();

    @Query("SELECT l FROM Localisation l LEFT JOIN FETCH l.niveau LEFT JOIN FETCH l.localisationParent WHERE l.idLocalisation = :id")
    Optional<Localisation> findByIdWithNiveau(@Param("id") Long id);

    List<Localisation> findByNiveauIdNiveau(Long idNiveau);

    List<Localisation> findByNomLocalisationContainingIgnoreCase(String nom);

    /** Niveau d'une localisation. */
    @Query("SELECT l.niveau.idNiveau FROM Localisation l WHERE l.idLocalisation = :id")
    Optional<Long> findNiveauIdOf(@Param("id") Long id);

    /** Toutes les localisations dont le niveau fait partie des niveaux donnés. */
    @Query("SELECT l.idLocalisation FROM Localisation l WHERE l.niveau.idNiveau IN :niveauIds")
    List<Long> findIdsByNiveauIds(@Param("niveauIds") Collection<Long> niveauIds);

    /** Paires (enfant, parent) pour descendre l'arbre des zones (ScopeService). */
    @Query("SELECT l.idLocalisation, l.localisationParent.idLocalisation FROM Localisation l WHERE l.localisationParent IS NOT NULL")
    List<Object[]> findChildParentPairs();

    /** Enfants directs d'une localisation (pour expansion géographique correcte). */
    @Query("SELECT l.idLocalisation FROM Localisation l WHERE l.localisationParent.idLocalisation = :parentId")
    List<Long> findChildIdsOf(@Param("parentId") Long parentId);

    /** Descendants récursifs via CTE (PostgreSQL) — optionnel si tu veux éviter la boucle Java. */
    @Query(value = """
            WITH RECURSIVE descendants AS (
                SELECT id_localisation FROM localisation WHERE id_localisation = :rootId
                UNION ALL
                SELECT l.id_localisation FROM localisation l
                INNER JOIN descendants d ON l.id_localisation_parent = d.id_localisation
            )
            SELECT id_localisation FROM descendants WHERE id_localisation <> :rootId
            """, nativeQuery = true)
    List<Long> findAllDescendantIdsOf(@Param("rootId") Long rootId);
}