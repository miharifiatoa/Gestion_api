package org.solohotseApi.repository;

import org.solohotseApi.entity.MediaSerieItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;

public interface MediaSerieItemRepository extends JpaRepository<MediaSerieItem, Long> {

    interface SerieStat {
        Long getIdSerie();
        Long getNb();
        LocalDateTime getDebut();
        LocalDateTime getFin();
    }

    List<MediaSerieItem> findByIdSerieOrderByDatePriseAsc(Long idSerie);
    List<MediaSerieItem> findByIdMedia(Long idMedia);
    boolean existsByIdSerieAndIdMedia(Long idSerie, Long idMedia);

    @Query("select i.idSerie as idSerie, count(i) as nb, min(i.datePrise) as debut, max(i.datePrise) as fin "
            + "from MediaSerieItem i group by i.idSerie")
    List<SerieStat> stats();
}