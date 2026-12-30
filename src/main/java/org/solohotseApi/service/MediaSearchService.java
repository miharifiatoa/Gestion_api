package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.media.MediaDto;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.Media;
import org.solohotseApi.repository.ActeurRepository;
import org.solohotseApi.repository.MediaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MediaSearchService {

    private final MediaRepository mediaRepo;
    private final ActeurRepository acteurRepo;

    @Transactional(readOnly = true)
    public Page<MediaDto> search(Specification<Media> spec, Pageable pageable) {
        return search(spec, pageable, false);
    }

    /**
     * @param publicView vrai pour les non-staff (anonyme / client) : le mapper
     *                   stripe GPS, OCR, clés de stockage et indicateurs
     *                   mineur / consentement.
     */
    @Transactional(readOnly = true)
    public Page<MediaDto> search(Specification<Media> spec, Pageable pageable, boolean publicView) {
        Page<Media> page = mediaRepo.findAll(spec, pageable);

        // Batch fetch des acteurs pour éviter le N+1
        Set<Long> ids = page.getContent().stream()
                .map(Media::getIdAuteur)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> noms = acteurRepo.findAllById(ids).stream()
                .collect(Collectors.toMap(Acteur::getIdActeur, Acteur::getNomUtilisateur));

        return page.map(m -> {
            MediaDto dto = MediaDto.from(m, publicView);     // ⬅️ mapper centralisé
            // Enrichissement : nom d'utilisateur de l'auteur
            dto.setNomAuteur(noms.get(m.getIdAuteur()));
            return dto;
        });
    }
}