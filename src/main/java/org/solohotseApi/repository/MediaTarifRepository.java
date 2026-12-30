package org.solohotseApi.repository;

import org.solohotseApi.entity.MediaTarif;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MediaTarifRepository extends JpaRepository<MediaTarif, Long> {
    Optional<MediaTarif> findByIdMedia(Long idMedia);
    List<MediaTarif> findByIdMediaIn(Collection<Long> ids);
}
