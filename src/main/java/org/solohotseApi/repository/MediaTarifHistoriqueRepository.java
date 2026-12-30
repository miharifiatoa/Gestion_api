package org.solohotseApi.repository;

import org.solohotseApi.entity.MediaTarifHistorique;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MediaTarifHistoriqueRepository extends JpaRepository<MediaTarifHistorique, Long> {
    List<MediaTarifHistorique> findByIdMediaOrderByModifieLeDesc(Long idMedia);
}
