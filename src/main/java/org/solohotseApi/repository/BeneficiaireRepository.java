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

    /** Bénéficiaire rattaché à une personne (relation 1-1), pour les garde-fous de périmètre. */
    Optional<Beneficiaire> findByPersonne_IdPersonne(Long idPersonne);

    /** Paires [idPersonne, idBeneficiaire] pour filtrer les personnes par périmètre sans charger les entités. */
    @Query("select b.personne.idPersonne, b.idBeneficiaire from Beneficiaire b where b.personne.idPersonne in :ids")
    List<Object[]> findPersonneIdBeneficiaireIdPairs(@Param("ids") Collection<Long> ids);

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