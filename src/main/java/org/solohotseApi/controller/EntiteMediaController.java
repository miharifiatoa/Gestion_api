package org.solohotseApi.controller;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.media.MediaDto;
import org.solohotseApi.service.MediaSearchService;
import org.solohotseApi.specification.SearchSpecs;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class EntiteMediaController {

    private final MediaSearchService mediaSearchService;

    @GetMapping("/api/programmes/{id}/medias")
    public Page<MediaDto> mediasDeProgramme(@PathVariable Long id, Pageable pageable) {
        return mediaSearchService.search(
                SearchSpecs.media(null, null, null, null, null, id, "programme"), pageable);
    }

    @GetMapping("/api/activites/{id}/medias")
    public Page<MediaDto> mediasDActivite(@PathVariable Long id, Pageable pageable) {
        return mediaSearchService.search(
                SearchSpecs.media(null, null, null, null, null, id, "activite"), pageable);
    }

    @GetMapping("/api/groupements/{id}/medias")
    public Page<MediaDto> mediasDeGroupement(@PathVariable Long id, Pageable pageable) {
        return mediaSearchService.search(
                SearchSpecs.media(null, null, null, null, null, id, "groupement"), pageable);
    }
}
