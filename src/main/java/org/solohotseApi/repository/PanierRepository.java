package org.solohotseApi.repository;

import org.solohotseApi.entity.Panier;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PanierRepository extends JpaRepository<Panier, Long> {
    Optional<Panier> findByIdActeur(Long idActeur);}
