package org.solohotseApi.repository;

import org.solohotseApi.entity.Activite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ActiviteRepository extends JpaRepository<Activite, Long>, JpaSpecificationExecutor<Activite> {

    @Query("SELECT a FROM Activite a LEFT JOIN FETCH a.programme")
    List<Activite> findAllWithProgramme();

    // Liste complète : programme, groupements, leur localisation et son niveau
    @Query("""
        SELECT DISTINCT a FROM Activite a
        JOIN FETCH a.programme
        LEFT JOIN FETCH a.groupements g
        LEFT JOIN FETCH g.localisation l
        LEFT JOIN FETCH l.niveau
        """)
    List<Activite> findAllWithGroupements();

    // Deuxième requête : attributs de ces activités (deux listes ne se chargent pas dans la même requête)
    @Query("SELECT DISTINCT a FROM Activite a LEFT JOIN FETCH a.attributDefinitions WHERE a IN :activites")
    List<Activite> fetchAttributs(@Param("activites") Collection<Activite> activites);

    @Query("SELECT a FROM Activite a LEFT JOIN FETCH a.programme LEFT JOIN FETCH a.attributDefinitions WHERE a.idActivite = :id")
    Optional<Activite> findByIdWithRelations(@Param("id") Long id);

    @Query("SELECT a FROM Activite a LEFT JOIN FETCH a.programme WHERE a.programme.idProgramme = :idProgramme")
    List<Activite> findByProgrammeIdProgrammeWithProgramme(@Param("idProgramme") Long idProgramme);

    List<Activite> findByNomActiviteContainingIgnoreCase(String nom);
    List<Activite> findByTypeActiviteContainingIgnoreCase(String type);
    List<Activite> findByObjectifActiviteContainingIgnoreCase(String obj);

    @Query("""
    SELECT COUNT(a) > 0 FROM Activite a JOIN a.groupements g
    WHERE a.idActivite = :idActivite AND g.idGroupement = :idGroupement
    """)
    boolean isGroupementDansActivite(@Param("idActivite") Long idActivite, @Param("idGroupement") Long idGroupement);

    @Query("SELECT a.idActivite FROM Activite a WHERE a.programme.idProgramme IN :progIds")
    List<Long> findIdsByProgrammeIds(@Param("progIds") Collection<Long> progIds);


    @Query("SELECT DISTINCT a.programme.idProgramme FROM Activite a WHERE a.idActivite IN :ids")
    List<Long> findProgrammeIdsByActiviteIds(@Param("ids") Collection<Long> ids);

    @Query("""
            SELECT COUNT(ac) > 0 FROM ActeurAcces ac
            JOIN Activite a ON a.idActivite = ac.idCible
            WHERE ac.acteur.idActeur = :idActeur
              AND ac.typeAcces = org.solohotseApi.entity.ActeurAcces.TypeAcces.ACTIVITE
              AND a.programme.idProgramme = :idProgramme
            """)
    boolean existsActeurAccesOnActiviteOfProgramme(
            @Param("idActeur") Long idActeur,
            @Param("idProgramme") Long idProgramme);
}