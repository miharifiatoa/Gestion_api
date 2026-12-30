package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.media.MediaTaxonDto;
import org.solohotseApi.dto.media.MediaTaxonWriteRequest;
import org.solohotseApi.entity.MediaTaxon;
import org.solohotseApi.repository.MediaTaxonRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MediaTaxonService {

    private final MediaTaxonRepository repo;

    @Transactional(readOnly = true)
    public List<MediaTaxonDto> list(MediaTaxon.Axe axe, boolean actifSeulement) {
        List<MediaTaxon> rows = actifSeulement
                ? repo.findByAxeAndActifTrueOrderByOrdreAscLibelleAsc(axe)
                : repo.findByAxeOrderByOrdreAscLibelleAsc(axe);
        return rows.stream().map(MediaTaxonDto::from).toList();
    }

    @Transactional
    public MediaTaxonDto create(MediaTaxonWriteRequest req) {
        MediaTaxon.Axe axe = MediaTaxon.Axe.valueOf(req.getAxe());
        if (repo.existsByAxeAndCodeIgnoreCase(axe, req.getCode())) {
            throw new IllegalArgumentException("Code déjà utilisé pour l'axe " + axe + " : " + req.getCode());
        }
        MediaTaxon t = MediaTaxon.builder()
                .axe(axe)
                .code(req.getCode().trim().toUpperCase())
                .libelle(req.getLibelle().trim())
                .description(req.getDescription())
                .idParent(req.getIdParent())
                .ordre(req.getOrdre() != null ? req.getOrdre() : 0)
                .actif(req.getActif() == null || req.getActif())
                .build();
        return MediaTaxonDto.from(repo.save(t));
    }

    @Transactional
    public MediaTaxonDto update(Long id, MediaTaxonWriteRequest req) {
        MediaTaxon t = repo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Taxon introuvable : " + id));
        MediaTaxon.Axe axe = MediaTaxon.Axe.valueOf(req.getAxe());
        if (!t.getCode().equalsIgnoreCase(req.getCode())
                && repo.existsByAxeAndCodeIgnoreCase(axe, req.getCode())) {
            throw new IllegalArgumentException("Code déjà utilisé : " + req.getCode());
        }
        t.setAxe(axe);
        t.setCode(req.getCode().trim().toUpperCase());
        t.setLibelle(req.getLibelle().trim());
        t.setDescription(req.getDescription());
        t.setIdParent(req.getIdParent());
        if (req.getOrdre() != null) t.setOrdre(req.getOrdre());
        if (req.getActif() != null) t.setActif(req.getActif());
        return MediaTaxonDto.from(repo.save(t));
    }

    @Transactional
    public void delete(Long id) {
        repo.deleteById(id);
    }
}