package org.solohotseApi.repository;

import org.solohotseApi.entity.Activite;
import org.solohotseApi.entity.AttributDefinition;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface AttributDefinitionRepository
        extends JpaRepository<AttributDefinition, Long>, JpaSpecificationExecutor<AttributDefinition> {

    /** Valeurs chargées : à n'utiliser qu'avec une collection non vide (le service doit le vérifier). */
    @Query("SELECT DISTINCT ad FROM AttributDefinition ad LEFT JOIN FETCH ad.valeurs WHERE ad.activite IN :activites")
    List<AttributDefinition> fetchValeurs(@Param("activites") Collection<Activite> activites);

    /** Liste légère : activité chargée, valeurs non chargées. */
    @Query("SELECT ad FROM AttributDefinition ad LEFT JOIN FETCH ad.activite")
    List<AttributDefinition> findAllWithActivite();

    /** Ancienne version, conservée pour les appelants existants ; charge TOUTES les valeurs. */
    @Query("SELECT DISTINCT ad FROM AttributDefinition ad LEFT JOIN FETCH ad.activite LEFT JOIN FETCH ad.valeurs")
    List<AttributDefinition> findAllWithRelations();

    @Query("SELECT ad FROM AttributDefinition ad LEFT JOIN FETCH ad.activite LEFT JOIN FETCH ad.valeurs WHERE ad.idAttribut = :id")
    Optional<AttributDefinition> findByIdWithRelations(@Param("id") Long id);

    @Query("SELECT ad FROM AttributDefinition ad JOIN FETCH ad.activite a WHERE a.idActivite = :idActivite")
    List<AttributDefinition> findByActiviteIdActiviteWithActivite(@Param("idActivite") Long idActivite);

    List<AttributDefinition> findByNomAttributContainingIgnoreCase(String nom);
    List<AttributDefinition> findByTypeDonneeContainingIgnoreCase(String type);

    @Query("SELECT a.idAttribut FROM AttributDefinition a WHERE a.activite.idActivite IN :ids")
    List<Long> findIdsByActiviteIds(@Param("ids") Collection<Long> ids);

    /* Doublons dans une même activité */
    boolean existsByActiviteIdActiviteAndNomAttributIgnoreCase(Long idActivite, String nomAttribut);
    boolean existsByActiviteIdActiviteAndNomAttributIgnoreCaseAndIdAttributNot(Long idActivite, String nomAttribut, Long idAttribut);

    /** Attribut requis : bénéficiaires des groupements participants sans aucune valeur. */
    @Query("""
        SELECT b.idBeneficiaire FROM Beneficiaire b
        WHERE b.groupement.idGroupement IN (
            SELECT g.idGroupement FROM Activite act JOIN act.groupements g WHERE act.idActivite = :idActivite)
          AND NOT EXISTS (
            SELECT 1 FROM ValeurAttribut v
            WHERE v.attribut.idAttribut = :idAttribut AND v.beneficiaire = b
              AND v.valeur IS NOT NULL AND TRIM(v.valeur) <> '')
        """)
    List<Long> idsBeneficiairesSansValeur(@Param("idActivite") Long idActivite, @Param("idAttribut") Long idAttribut);
}