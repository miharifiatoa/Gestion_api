package org.solohotseApi.repository;

import org.solohotseApi.entity.MediaLien;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MediaLienRepository extends JpaRepository<MediaLien, Long> {
    List<MediaLien> findByMedia_IdMedia(Long idMedia);
}
