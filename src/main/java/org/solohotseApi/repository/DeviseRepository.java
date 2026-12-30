package org.solohotseApi.repository;

import org.solohotseApi.entity.Devise;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DeviseRepository extends JpaRepository<Devise, String> {

    /** Toutes les devises actives, triées par ordre. */
    List<Devise> findByActifTrueOrderByOrdreAsc();

    /** Toutes les devises (actives ou non). */
    List<Devise> findAllByOrderByOrdreAsc();

    /** Une devise par son code (case-insensitive). */
    Optional<Devise> findByCodeIgnoreCase(String code);

    /** Vérifie si un code existe. */
    boolean existsByCodeIgnoreCase(String code);
}