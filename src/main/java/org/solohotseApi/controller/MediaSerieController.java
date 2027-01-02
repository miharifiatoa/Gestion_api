package org.solohotseApi.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.media.*;
import org.solohotseApi.service.MediaClassificationService;
import org.solohotseApi.service.MediaSerieService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/media-series")
@RequiredArgsConstructor
public class MediaSerieController {

    private final MediaSerieService service;
    private final MediaClassificationService classificationService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('MEDIA_READ','ALL')")
    public List<MediaSerieDto> list() {
        return service.listAll();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('MEDIA_READ','ALL')")
    public MediaSerieDto get(@PathVariable Long id) {
        return service.get(id);
    }

    @GetMapping("/{id}/items")
    @PreAuthorize("hasAnyAuthority('MEDIA_READ','ALL')")
    public List<MediaSerieItemDto> items(@PathVariable Long id) {
        return service.items(id);
    }

    @GetMapping("/media/{idMedia}/series")   // F-21 : était doublé sous /api/media-series/api/media/...
    @PreAuthorize("hasAnyAuthority('MEDIA_READ','ALL')")
    public List<MediaSerieItemDto> seriesOfMedia(@PathVariable Long idMedia) {
        return service.itemsOfMedia(idMedia);
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('MEDIA_WRITE','ALL')")
    public ResponseEntity<MediaSerieDto> create(
            @RequestBody @Valid MediaSerieWriteRequest req,
            @AuthenticationPrincipal UserDetails user) {
        String auteur = user != null ? user.getUsername() : null;
        return ResponseEntity.status(201).body(service.create(req, auteur));
    }

    @PostMapping("/from-media/{idMedia}")
    @PreAuthorize("hasAnyAuthority('MEDIA_WRITE','ALL')")
    public ResponseEntity<MediaSerieDto> createFromMedia(
            @PathVariable Long idMedia,
            @RequestBody(required = false) @Valid MediaSerieWriteRequest req,
            @AuthenticationPrincipal UserDetails user) {

        String auteur = user != null ? user.getUsername() : null;
        MediaSerieWriteRequest body = req != null ? req : MediaSerieWriteRequest.builder().build();
        try {
            return ResponseEntity.status(201).body(service.createFromMedia(idMedia, body, auteur));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(null);
        }
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('MEDIA_WRITE','ALL')")
    public MediaSerieDto update(@PathVariable Long id, @RequestBody @Valid MediaSerieWriteRequest req) {
        return service.update(id, req);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('MEDIA_WRITE','ALL')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/items")
    @PreAuthorize("hasAnyAuthority('MEDIA_WRITE','ALL')")
    public ResponseEntity<MediaSerieItemDto> addItem(
            @PathVariable Long id,
            @RequestBody @Valid MediaSerieItemWriteRequest req) {
        return ResponseEntity.status(201).body(service.addItem(id, req, "MANUEL"));
    }

    @DeleteMapping("/{id}/items/{idMedia}")
    @PreAuthorize("hasAnyAuthority('MEDIA_WRITE','ALL')")
    public ResponseEntity<Void> removeItem(@PathVariable Long id, @PathVariable Long idMedia) {
        service.removeItem(id, idMedia);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/classification")
    @Transactional(readOnly = true)
    public ResponseEntity<MediaClassificationDto> getClassification(@PathVariable Long id) {
        return classificationService.get(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}/classification")
    @PreAuthorize("hasAnyAuthority('MEDIA_WRITE', 'ALL')")
    public MediaClassificationDto upsertClassification(
         @PathVariable Long id,
         @RequestBody @Valid MediaClassificationWriteRequest req) {
        return classificationService.upsert(id, req.toDto());
    }
}