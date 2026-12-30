package org.solohotseApi.repository;

import org.solohotseApi.entity.MediaTaxon;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MediaTaxonRepository extends JpaRepository<MediaTaxon, Long> {
    List<MediaTaxon> findByAxeAndActifTrueOrderByOrdreAscLibelleAsc(MediaTaxon.Axe axe);
    List<MediaTaxon> findByAxeOrderByOrdreAscLibelleAsc(MediaTaxon.Axe axe);
    Optional<MediaTaxon> findByAxeAndCodeIgnoreCase(MediaTaxon.Axe axe, String code);
    Optional<MediaTaxon> findFirstByAxeAndLibelleIgnoreCase(MediaTaxon.Axe axe, String libelle);
    boolean existsByAxeAndCodeIgnoreCase(MediaTaxon.Axe axe, String code);
}