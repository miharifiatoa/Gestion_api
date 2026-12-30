package org.solohotseApi.repository;

import org.solohotseApi.entity.RoleActeur;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface RoleActeurRepository extends JpaRepository<RoleActeur, Long>, JpaSpecificationExecutor<RoleActeur> {

    // --- Tes méthodes de base gardées ---
    Optional<RoleActeur> findByDesignationRole(String s);
    boolean existsByDesignationRole(String s);


    Optional<RoleActeur> findByCode(String code);
    Optional<RoleActeur> findByCodeIgnoreCase(String code);
    boolean existsByCode(String code);
    boolean existsByCodeIgnoreCase(String code);

    Optional<RoleActeur> findByDesignationRoleIgnoreCase(String designationRole);


    @EntityGraph(attributePaths = {"permissions", "localisationIds", "programmeIds", "groupementIds", "niveauIds"})
    @Query("SELECT r FROM RoleActeur r")
    List<RoleActeur> findAllWithScopes();


    @EntityGraph(attributePaths = {
            "permissions",
            "localisationIds",
            "programmeIds",
            "groupementIds",
            "niveauIds"
    })
    @Query("SELECT r FROM RoleActeur r WHERE r.idRoleActeur = :id")
    Optional<RoleActeur> findByIdWithScopes(@Param("id") Long id);

    @EntityGraph(attributePaths = {"permissions", "localisationIds"})
    Optional<RoleActeur> findByIdRoleActeur(Long id);


    List<RoleActeur> findByAccesGlobalTrue();
    List<RoleActeur> findByAccesGlobalFalse();

    @Query("SELECT r FROM RoleActeur r WHERE :locId MEMBER OF r.localisationIds")
    List<RoleActeur> findByLocalisationId(Long locId);


    @Query("SELECT r FROM RoleActeur r WHERE r.isSystem = false")
    List<RoleActeur> findAllNonSystem();

    boolean existsByIsSystemTrueAndIdRoleActeur(Long id);
}