package org.solohotseApi.repository;

import org.solohotseApi.entity.Groupement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface GroupementRepository extends JpaRepository<Groupement, Long>, JpaSpecificationExecutor<Groupement> {
    @Query("SELECT g FROM Groupement g LEFT JOIN FETCH g.localisation")
    List<Groupement> findAllWithLocalisation();
    @Query("SELECT g FROM Groupement g LEFT JOIN FETCH g.localisation WHERE g.idGroupement = :id")
    Optional<Groupement> findByIdWithLocalisation(@Param("id") Long id);
    List<Groupement> findByLocalisationIdLocalisation(Long idLocalisation);
    List<Groupement> findByNomGroupementContainingIgnoreCase(String nom);

    @Query("SELECT g.idGroupement FROM Groupement g WHERE g.localisation.idLocalisation IN :locIds")
    List<Long> findIdsByLocalisations(@Param("locIds") Collection<Long> locIds);
}