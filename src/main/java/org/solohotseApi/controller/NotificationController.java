package org.solohotseApi.controller;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.notification.NotificationDto;
import org.solohotseApi.security.CurrentActeur;
import org.solohotseApi.service.NotificationService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService service;

    /** Boîte de réception de l'acteur connecté (destinataire direct + audience TOUS). */
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public Page<NotificationDto> inbox(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Pageable p = PageRequest.of(page, Math.min(size, 100));
        return service.inbox(CurrentActeur.requireId(), p);
    }

    /** Nombre de notifications non lues (badge UI). */
    @GetMapping("/count-non-lues")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Long> countNonLues() {
        return Map.of("count", service.countNonLues(CurrentActeur.requireId()));
    }

    /** F-09 : création d'une notification (staff NOTIFICATION_WRITE). */
    @PostMapping
    @PreAuthorize("hasAnyAuthority('NOTIFICATION_WRITE','ALL')")
    public ResponseEntity<?> creer(@RequestBody org.solohotseApi.service.NotificationService.CreationDemande b) {
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED).body(service.creerDepuis(b));
    }

    @PatchMapping("/{id}/lue")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> marquerLue(@PathVariable Long id) {
        // Le service vérifie que la notification est destinée à CET acteur (sinon 403).
        service.marquerLue(id, CurrentActeur.requireId());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/tout-lu")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> marquerToutesLues() {
        service.marquerToutesLues(CurrentActeur.requireId());
        return ResponseEntity.noContent().build();
    }
}