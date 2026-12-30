package org.solohotseApi.repository;

import org.solohotseApi.entity.MediaClassification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MediaClassificationRepository extends JpaRepository<MediaClassification, Long> {
    Optional<MediaClassification> findByIdMedia(Long idMedia);
    List<MediaClassification> findByIdMediaIn(Collection<Long> idMedias);
}