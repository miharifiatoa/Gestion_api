package org.solohotseApi.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.media.MediaClassificationDto;
import org.solohotseApi.dto.media.MediaClassificationWriteRequest;
import org.solohotseApi.service.MediaClassificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/media")
@RequiredArgsConstructor
public class MediaClassificationController {

    private final MediaClassificationService service;

    @GetMapping("/{idMedia}/classification")
    @PreAuthorize("hasAnyAuthority('MEDIA_READ','ALL')")
    public ResponseEntity<MediaClassificationDto> get(@PathVariable Long idMedia) {
        return service.get(idMedia)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/classifications")
    @PreAuthorize("hasAnyAuthority('MEDIA_READ','ALL')")
    public Map<Long, MediaClassificationDto> getMany(@RequestParam List<Long> ids) {
        return service.getMany(ids);
    }

    @PutMapping("/{idMedia}/classification")
    @PreAuthorize("hasAnyAuthority('MEDIA_WRITE','ALL')")
    public MediaClassificationDto upsert(
            @PathVariable Long idMedia,
            @RequestBody @Valid MediaClassificationWriteRequest req) {
        return service.upsert(idMedia, req.toDto());
    }

    @DeleteMapping("/{idMedia}/classification")
    @PreAuthorize("hasAnyAuthority('MEDIA_WRITE','ALL')")
    public ResponseEntity<Void> delete(@PathVariable Long idMedia) {
        service.delete(idMedia);
        return ResponseEntity.noContent().build();
    }
}