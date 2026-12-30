package org.solohotseApi.repository;

import org.solohotseApi.entity.MediaMetadonnees;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MediaMetadonneesRepository extends JpaRepository<MediaMetadonnees, Long> {
    Optional<MediaMetadonnees> findByMedia_IdMedia(Long idMedia);
}