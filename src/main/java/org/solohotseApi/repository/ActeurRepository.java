package org.solohotseApi.repository;

import org.solohotseApi.entity.Acteur;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ActeurRepository extends JpaRepository<Acteur, Long>, JpaSpecificationExecutor<Acteur> {

    Optional<Acteur> findByNomUtilisateur(String nomUtilisateur);
    boolean existsByNomUtilisateur(String nomUtilisateur);

    /** Acteurs (autre que celui donné) porteurs du rôle indiqué — protection du dernier admin-sys. */
    long countByRole_CodeIgnoreCaseAndIdActeurNot(String code, Long idActeur);

    /** La personne est-elle aussi utilisée par un autre acteur ? (Personne partagée) */
    boolean existsByPersonne_IdPersonneAndIdActeurNot(Long idPersonne, Long idActeur);

    // "role.permissions" est indispensable : le graphe Spring Data est en mode
    // FETCH (tout attribut non listé devient LAZY, même un @ElementCollection
    // EAGER), et le filtre JWT lit les permissions HORS transaction
    // (open-in-view=false) — sans ce chemin, LazyInitializationException.
    @EntityGraph(attributePaths = {"role", "role.permissions", "personne"})
    @Query("SELECT a FROM Acteur a WHERE a.idActeur = :id")
    Optional<Acteur> findByIdWithRoleAndPersonne(@Param("id") Long id);

    @Query("SELECT a FROM Acteur a LEFT JOIN FETCH a.personne p LEFT JOIN FETCH a.role WHERE p.email = :email")
    Optional<Acteur> findByPersonneEmail(@Param("email") String email);

    @Query("SELECT a FROM Acteur a LEFT JOIN FETCH a.role LEFT JOIN FETCH a.personne WHERE a.role.idRoleActeur = :idRole")
    List<Acteur> findByRoleId(@Param("idRole") Long idRole);

    // Recherche simple LIKE
    List<Acteur> findByNomUtilisateurContainingIgnoreCase(String nom);

    @Query("SELECT a FROM Acteur a LEFT JOIN FETCH a.personne p LEFT JOIN FETCH a.role WHERE LOWER(p.email) = LOWER(:email)")
    Optional<Acteur> findByEmailIgnoreCase(@Param("email") String email);

    @EntityGraph(attributePaths = {"role", "role.permissions", "personne"})
    @Query("SELECT a FROM Acteur a")
    List<Acteur> findAllWithRoleAndPersonne();
}