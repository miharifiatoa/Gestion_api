package org.solohotseApi.repository;

import org.solohotseApi.entity.Personne;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.util.List;

@Repository
public interface PersonneRepository extends JpaRepository<Personne, Long>, JpaSpecificationExecutor<Personne> {
    Optional<Personne> findByEmail(String email);
    Optional<Personne> findByCin(String cin);
    List<Personne> findByNomCompletContainingIgnoreCase(String nomComplet);
    boolean existsByCin(String cin);
    boolean existsByEmail(String email);
    boolean existsByCinAndIdPersonneNot(String cin, Long idPersonne);
    boolean existsByEmailAndIdPersonneNot(String email, Long idPersonne);
}