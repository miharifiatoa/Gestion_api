package org.solohotseApi.repository;

import org.solohotseApi.entity.Activite;
import org.solohotseApi.entity.AttributDefinition;
import org.solohotseApi.entity.ValeurAttribut;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ValeurAttributRepository extends JpaRepository<ValeurAttribut, Long>, JpaSpecificationExecutor<ValeurAttribut> {
    @Query("SELECT va FROM ValeurAttribut va LEFT JOIN FETCH va.attribut LEFT JOIN FETCH va.beneficiaire WHERE va.idValeur = :id")
    Optional<ValeurAttribut> findByIdWithAttribut(@Param("id") Long id);
    @Query("SELECT va FROM ValeurAttribut va LEFT JOIN FETCH va.attribut WHERE va.attribut.idAttribut = :idAttribut")
    List<ValeurAttribut> findByAttributIdAttribut(@Param("idAttribut") Long idAttribut);

    List<ValeurAttribut> findByValeurContainingIgnoreCase(String valeur);

    @Query("""
    SELECT DISTINCT va FROM ValeurAttribut va
    LEFT JOIN FETCH va.attribut a
    LEFT JOIN FETCH a.activite
    LEFT JOIN FETCH va.beneficiaire b
    LEFT JOIN FETCH b.personne
    """)
    List<ValeurAttribut> findAllWithAttribut();

    // Valeurs d'un bénéficiaire, avec l'attribut et son activité
    @Query("""
    SELECT va FROM ValeurAttribut va
    JOIN FETCH va.attribut a
    LEFT JOIN FETCH a.activite
    WHERE va.beneficiaire.idBeneficiaire = :idBeneficiaire
    ORDER BY va.dateSaisie DESC
    """)
    List<ValeurAttribut> findByBeneficiaire(@Param("idBeneficiaire") Long idBeneficiaire);

    // Valeurs d'un attribut, avec le bénéficiaire et sa personne
    @Query("""
    SELECT va FROM ValeurAttribut va
    LEFT JOIN FETCH va.beneficiaire b
    LEFT JOIN FETCH b.personne
    WHERE va.attribut.idAttribut = :idAttribut
    ORDER BY va.dateSaisie DESC
    """)
    List<ValeurAttribut> findByAttributWithBeneficiaire(@Param("idAttribut") Long idAttribut);

    @Query("""
    SELECT DISTINCT ad FROM AttributDefinition ad
    LEFT JOIN FETCH ad.valeurs v
    LEFT JOIN FETCH v.beneficiaire b
    LEFT JOIN FETCH b.personne
    WHERE ad.activite IN :activites
    """)
    List<AttributDefinition> fetchValeurs(@Param("activites") Collection<Activite> activites);

    boolean existsByAttributIdAttribut(Long idAttribut);
}