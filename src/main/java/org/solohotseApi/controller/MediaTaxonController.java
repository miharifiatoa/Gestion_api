package org.solohotseApi.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.media.MediaTaxonDto;
import org.solohotseApi.dto.media.MediaTaxonWriteRequest;
import org.solohotseApi.entity.MediaTaxon;
import org.solohotseApi.service.MediaTaxonService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/media-taxons")
@RequiredArgsConstructor
public class MediaTaxonController {

    private final MediaTaxonService service;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('MEDIA_READ','ALL')")
    public List<MediaTaxonDto> list(
            @RequestParam(defaultValue = "CATEGORIE") MediaTaxon.Axe axe,
            @RequestParam(defaultValue = "true") boolean actifSeulement) {
        return service.list(axe, actifSeulement);
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('MEDIA_WRITE','ALL')")
    public ResponseEntity<MediaTaxonDto> create(@RequestBody @Valid MediaTaxonWriteRequest req) {
        return ResponseEntity.status(201).body(service.create(req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('MEDIA_WRITE','ALL')")
    public MediaTaxonDto update(@PathVariable Long id, @RequestBody @Valid MediaTaxonWriteRequest req) {
        return service.update(id, req);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('MEDIA_WRITE','ALL')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}