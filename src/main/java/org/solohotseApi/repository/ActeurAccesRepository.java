package org.solohotseApi.repository;

import org.solohotseApi.entity.ActeurAcces;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ActeurAccesRepository extends JpaRepository<ActeurAcces, Long> {

    List<ActeurAcces> findByActeurIdActeur(Long idActeur);

    List<ActeurAcces> findByActeurIdActeurAndTypeAcces(Long idActeur, ActeurAcces.TypeAcces type);

    /** F-09 : acteurs disposant d'un accès à la cible (type + id). */
    @Query("SELECT DISTINCT a.acteur.idActeur FROM ActeurAcces a " +
           "WHERE a.typeAcces = :type AND a.idCible = :idCible")
    List<Long> findActeurIdsByTypeAccesAndIdCible(@Param("type") ActeurAcces.TypeAcces type,
                                                  @Param("idCible") Long idCible);

    Optional<ActeurAcces> findByActeurIdActeurAndTypeAccesAndIdCible(
            Long idActeur, ActeurAcces.TypeAcces type, Long idCible);

    @Modifying @Transactional
    @Query("DELETE FROM ActeurAcces a WHERE a.acteur.idActeur = :idActeur")
    void deleteByActeurId(@Param("idActeur") Long idActeur);

    @Modifying @Transactional
    @Query("DELETE FROM ActeurAcces a WHERE a.acteur.idActeur = :idActeur AND a.typeAcces = :type")
    void deleteByActeurIdAndType(@Param("idActeur") Long idActeur, @Param("type") ActeurAcces.TypeAcces type);

    // Compte d'acteurs affectés à une cible (pour info côté UI)
    @Query("SELECT COUNT(DISTINCT a.acteur.idActeur) FROM ActeurAcces a " +
            "WHERE a.typeAcces = :type AND a.idCible = :idCible")
    long countActeursByCible(@Param("type") ActeurAcces.TypeAcces type,
                             @Param("idCible") Long idCible);

    /* ═══════════ Requêtes ciblées (garde-fous performants) ═══════════ */

    /** Check booléen rapide : l'acteur a-t-il un accès direct (type, cible) ? */
    @Query("SELECT COUNT(a) > 0 FROM ActeurAcces a WHERE a.acteur.idActeur = :idActeur " +
            "AND a.typeAcces = :type AND a.idCible = :idCible")
    boolean existsByActeurAndCible(@Param("idActeur") Long idActeur,
                                   @Param("type") ActeurAcces.TypeAcces type,
                                   @Param("idCible") Long idCible);

    /** Toutes les cibles d'un type donné pour un acteur (projection légère). */
    @Query("SELECT a.idCible FROM ActeurAcces a WHERE a.acteur.idActeur = :idActeur " +
            "AND a.typeAcces = :type")
    List<Long> findCibleIdsByActeurAndType(@Param("idActeur") Long idActeur,
                                           @Param("type") ActeurAcces.TypeAcces type);

    /** Cibles d'un type donné pour un acteur, avec filtre sur inclureEnfants. */
    @Query("SELECT a.idCible FROM ActeurAcces a WHERE a.acteur.idActeur = :idActeur " +
            "AND a.typeAcces = :type AND a.inclureEnfants = :inclureEnfants")
    List<Long> findCibleIdsByActeurAndTypeAndInclureEnfants(
            @Param("idActeur") Long idActeur,
            @Param("type") ActeurAcces.TypeAcces type,
            @Param("inclureEnfants") Boolean inclureEnfants);

    /** Vérifie si un acteur a accès à AU MOINS une des cibles données. */
    @Query("SELECT COUNT(a) > 0 FROM ActeurAcces a WHERE a.acteur.idActeur = :idActeur " +
            "AND a.typeAcces = :type AND a.idCible IN :idCibles")
    boolean existsByActeurAndCibles(@Param("idActeur") Long idActeur,
                                    @Param("type") ActeurAcces.TypeAcces type,
                                    @Param("idCibles") Collection<Long> idCibles);
}