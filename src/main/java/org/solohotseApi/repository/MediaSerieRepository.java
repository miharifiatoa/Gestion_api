package org.solohotseApi.repository;

import org.solohotseApi.entity.MediaSerie;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MediaSerieRepository extends JpaRepository<MediaSerie, Long> {
    List<MediaSerie> findByAutoRattachementTrueAndLatitudeNotNullAndLongitudeNotNull();
    List<MediaSerie> findAllByOrderByTitreAsc();
}