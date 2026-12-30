package org.solohotseApi.repository;

import org.solohotseApi.entity.Beneficiaire;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface BeneficiaireRepository extends JpaRepository<Beneficiaire, Long>, JpaSpecificationExecutor<Beneficiaire> {
    @Query("""
    select b from Beneficiaire b
    join fetch b.groupement g
    left join fetch g.localisation l
    left join fetch l.niveau
    join fetch b.personne
    """)
    List<Beneficiaire> findAllWithGroupement();

    @Query("""
    select b from Beneficiaire b
    join fetch b.groupement g
    left join fetch g.localisation l
    left join fetch l.niveau
    join fetch b.personne
    where b.idBeneficiaire = :id
    """)
    Optional<Beneficiaire> findByIdWithGroupement(@Param("id") Long id);
    boolean existsByCodeIdentificationBeneficiaire(String code);
    boolean existsByPersonneIdPersonne(Long idPersonne);
    List<Beneficiaire> findByCodeIdentificationBeneficiaireContainingIgnoreCase(String code);
    @Query("SELECT b.idBeneficiaire FROM Beneficiaire b WHERE b.groupement.idGroupement IN :ids")
    List<Long> findIdsByGroupementIds(@Param("ids") Collection<Long> ids);
}