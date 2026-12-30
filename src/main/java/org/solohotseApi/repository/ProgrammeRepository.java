package org.solohotseApi.repository;

import org.solohotseApi.entity.Programme;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProgrammeRepository extends JpaRepository<Programme, Long>, JpaSpecificationExecutor<Programme> {
    @Query("SELECT DISTINCT p FROM Programme p LEFT JOIN FETCH p.activites")
    List<Programme> findAllWithActivites();
    @Query("SELECT p FROM Programme p LEFT JOIN FETCH p.activites WHERE p.idProgramme = :id")
    Optional<Programme> findByIdWithActivites(Long id);

    List<Programme> findByNomProgrammeContainingIgnoreCase(String nom);
    List<Programme> findByDescriptionContainingIgnoreCase(String desc);
    List<Programme> findByCollaborateurContainingIgnoreCase(String collab);
}