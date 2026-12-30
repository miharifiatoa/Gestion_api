package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.media.MediaClassificationDto;
import org.solohotseApi.entity.MediaClassification;
import org.solohotseApi.entity.MediaTaxon;
import org.solohotseApi.repository.MediaClassificationRepository;
import org.solohotseApi.repository.MediaTaxonRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MediaClassificationService {

    private final MediaClassificationRepository repo;
    private final MediaTaxonRepository taxonRepo;

    @Transactional(readOnly = true)
    public Optional<MediaClassificationDto> get(Long idMedia) {
        return repo.findByIdMedia(idMedia)
                .map(MediaClassificationDto::from);
    }

    @Transactional(readOnly = true)
    public Map<Long, MediaClassificationDto> getMany(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) return Map.of();
        return repo.findByIdMediaIn(ids).stream()
                .map(this::enrich)
                .collect(Collectors.toMap(MediaClassificationDto::getIdMedia, d -> d));
    }

    @Transactional
    public MediaClassificationDto upsert(Long idMedia, MediaClassificationDto req) {
        MediaClassification c = repo.findByIdMedia(idMedia)
                .orElseGet(() -> MediaClassification.builder().idMedia(idMedia).build());

        c.setIdCategorie(req.getIdCategorie());
        c.setIdNature(req.getIdNature());
        c.setLangue(req.getLangue());
        c.setMotsCles(req.getMotsCles() == null || req.getMotsCles().isEmpty()
                ? null
                : String.join(",", req.getMotsCles().stream().map(String::trim).filter(s -> !s.isEmpty()).toList()));

        return enrich(repo.save(c));
    }

    @Transactional
    public void delete(Long idMedia) {
        repo.findByIdMedia(idMedia).ifPresent(repo::delete);
    }

    private MediaClassificationDto enrich(MediaClassification c) {
        String cat = null, nat = null;
        if (c.getIdCategorie() != null) {
            cat = taxonRepo.findById(c.getIdCategorie()).map(MediaTaxon::getLibelle).orElse(null);
        }
        if (c.getIdNature() != null) {
            nat = taxonRepo.findById(c.getIdNature()).map(MediaTaxon::getLibelle).orElse(null);
        }
        List<String> mots = c.getMotsCles() == null || c.getMotsCles().isBlank()
                ? List.of()
                : Arrays.stream(c.getMotsCles().split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        return MediaClassificationDto.builder()
                .idMedia(c.getIdMedia())
                .idCategorie(c.getIdCategorie())
                .categorieLibelle(cat)
                .idNature(c.getIdNature())
                .natureLibelle(nat)
                .langue(c.getLangue())
                .motsCles(mots)
                .build();
    }
}