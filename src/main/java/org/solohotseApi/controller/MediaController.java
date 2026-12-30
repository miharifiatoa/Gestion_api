package org.solohotseApi.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.solohotseApi.dto.media.MediaDto;
import org.solohotseApi.entity.Media;
import org.solohotseApi.entity.MediaLien;
import org.solohotseApi.repository.MediaRepository;
import org.solohotseApi.security.CurrentActeur;
import org.solohotseApi.security.Roles;
import org.solohotseApi.security.Scope;
import org.solohotseApi.security.ScopeService;
import org.solohotseApi.service.MediaEditService;
import org.solohotseApi.service.MediaService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@RestController
@RequestMapping("/api/media")
public class MediaController {

    /** Autorités considérées comme « modération » : peuvent modifier les médias des autres. */
    private static final Set<String> ADMIN_AUTHORITIES =
            Set.of("ALL", "MEDIA_PUBLIER", "MEDIA_VALIDER", "ROLE_ADMIN", "admin-sys", "admin");

    private final MediaService mediaService;
    private final org.solohotseApi.i18n.Messages messages;
    private final MediaEditService mediaEditService;
    private final MediaRepository mediaRepo;
    private final ScopeService scope;

    public MediaController(MediaService mediaService, MediaEditService mediaEditService,
                           MediaRepository mediaRepo, ScopeService scope,
                           org.solohotseApi.i18n.Messages messages) {
        this.mediaService = mediaService;
        this.mediaEditService = mediaEditService;
        this.mediaRepo = mediaRepo;
        this.scope = scope;
        this.messages = messages;
    }

    /** Staff non global : peut-il lire ce média ? (modération, auteur, public ou périmètre via les liens) */
    private boolean visible(Media m, Long idActeur, Authentication auth) {
        boolean moderation = auth != null && auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).anyMatch(ADMIN_AUTHORITIES::contains);
        if (moderation) return true;
        if (idActeur != null && Objects.equals(m.getIdAuteur(), idActeur)) return true;
        if (Boolean.TRUE.equals(m.getEstPublic())) return true;
        Scope s = scope.get();
        if (s.global()) return true;
        for (MediaLien l : m.getLiens()) {
            if (l.getIdProgramme() != null && s.programmes().contains(l.getIdProgramme())) return true;
            if (l.getIdActivite() != null && s.activites().contains(l.getIdActivite())) return true;
            if (l.getIdGroupement() != null && s.groupements().contains(l.getIdGroupement())) return true;
            if (l.getIdLocalisation() != null && s.localisations().contains(l.getIdLocalisation())) return true;
            if (l.getIdBeneficiaire() != null && s.beneficiaires().contains(l.getIdBeneficiaire())) return true;
        }
        return false;
    }

    // ── DTOs inline ─────────────────────────────────────────────────────

    public record PrepareReq(String filename, String mime, Long taille, String titre, String description) {}
    public record PrepareRes(Long idMedia, String objectKey, String uploadUrl, int expiresIn) {}

    /** Les champs absents (null) ne sont pas modifiés. */
    public record PatchReq(@Size(max = 255) String titre,
                           @Size(max = 5000) String description,
                           @Size(max = 255) String credit,
                           Boolean estPublic, Boolean contientPersonne,
                           Boolean contientMineur, Boolean consentement) {}

    public record StatutReq(Media.MediaStatut statut) {}

    /** Commentaire optionnel lors de la validation. */
    public record ValidationReq(@Size(max = 2000) String commentaire) {}

    /** Motif optionnel (mais recommandé) lors du rejet. */
    public record RejetReq(@Size(max = 2000) String motif) {}

    // ── 1. Préparation de l'upload ──────────────────────────────────────

    @PostMapping("/uploads")
    public ResponseEntity<?> prepare(@RequestBody PrepareReq req) throws Exception {
        try {
            var p = mediaService.prepareUpload(req.filename(), req.mime(), req.taille(), req.titre(), req.description());
            return ResponseEntity.ok(new PrepareRes(p.idMedia(), p.objectKey(), p.url(), p.expiresInSeconds()));
        } catch (IllegalArgumentException e) {
            // ex. taille déclarée au-delà du plafond app.upload.max-size-mb
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    // ── 2. Confirmation de l'upload (MinIO + Tika, PAS de pipeline) ─────

    /**
     * Confirme l'upload : vérifie MinIO + Tika.
     * Le média passe en {@code EN_ATTENTE_VALIDATION}. Le pipeline n'est PAS lancé :
     * un administrateur doit valider via {@code POST /{id}/valider}.
     */
    @PostMapping("/{id}/confirm")
    public ResponseEntity<?> confirm(@PathVariable Long id,
                                     @AuthenticationPrincipal Long idActeur,
                                     Authentication auth) throws Exception {
        Media media = mediaRepo.findById(id).orElse(null);
        if (media == null || media.getSupprimeLe() != null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", messages.t("erreur.media.introuvable")));
        }
        // Seul l'auteur du dépôt ou la modération peut confirmer l'upload :
        // un contributeur ne peut pas confirmer le média d'un autre.
        boolean moderation = auth != null && auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).anyMatch(ADMIN_AUTHORITIES::contains);
        if (!moderation && (idActeur == null || !Objects.equals(media.getIdAuteur(), idActeur))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", messages.t("erreur.media.confirmation.auteur")));
        }
        try {
            mediaService.confirmUpload(id);
            return ResponseEntity.noContent().build();
        } catch (SecurityException e) {
            // Type de fichier non autorisé ou taille hors plafond : refus côté serveur
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    // ── 3. Validation / rejet admin ─────────────────────────────────────

    /** Valide un média en attente : lance le pipeline (hash, antivirus, EXIF, variantes…). */
    @PostMapping("/{id}/valider")
    @PreAuthorize("hasAnyAuthority('MEDIA_VALIDER','MEDIA_PUBLIER','ALL','ROLE_ADMIN','admin-sys','admin')")
    public ResponseEntity<?> valider(@PathVariable Long id,
                                     @RequestBody(required = false) ValidationReq req) {
        try {
            Long idAdmin = CurrentActeur.requireId();
            mediaService.validerMedia(id, idAdmin, req != null ? req.commentaire() : null);
            return ResponseEntity.noContent().build();
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("message", e.getMessage()));
        }
    }

    /** Rejette un média en attente (avec motif). Le binaire reste en MinIO. */
    @PostMapping("/{id}/rejeter")
    @PreAuthorize("hasAnyAuthority('MEDIA_VALIDER','MEDIA_PUBLIER','ALL','ROLE_ADMIN','admin-sys','admin')")
    public ResponseEntity<?> rejeter(@PathVariable Long id,
                                     @RequestBody(required = false) RejetReq req) {
        try {
            Long idAdmin = CurrentActeur.requireId();
            mediaService.rejeterMedia(id, idAdmin, req != null ? req.motif() : null);
            return ResponseEntity.noContent().build();
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("message", e.getMessage()));
        }
    }

    // ── 4. Modification partielle des métadonnées ───────────────────────

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('MEDIA_WRITE','MEDIA_DEPOSER','MEDIA_PUBLIER','ALL')")
    public ResponseEntity<?> modifier(@PathVariable Long id, @RequestBody @Valid PatchReq req,
                                      @AuthenticationPrincipal Long idActeur, Authentication auth) {
        boolean admin = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).anyMatch(ADMIN_AUTHORITIES::contains);
        try {
            return ResponseEntity.ok(mediaEditService.modifier(id,
                    new MediaEditService.Patch(req.titre(), req.description(), req.credit(), req.estPublic(),
                            req.contientPersonne(), req.contientMineur(), req.consentement()),
                    idActeur, admin));
        } catch (MediaEditService.EditException e) {
            return ResponseEntity.status(e.status()).body(Map.of("message", e.getMessage()));
        }
    }

    // ── 5. Changement de statut direct (admin) ──────────────────────────

    @PatchMapping("/{id}/statut")
    @PreAuthorize("hasAnyAuthority('MEDIA_PUBLIER','ALL','ROLE_ADMIN','admin-sys','admin')")
    public ResponseEntity<?> statut(@PathVariable Long id, @RequestBody StatutReq req) {
        try {
            return ResponseEntity.ok(mediaEditService.changerStatut(id, req.statut()));
        } catch (MediaEditService.EditException e) {
            return ResponseEntity.status(e.status()).body(Map.of("message", e.getMessage()));
        }
    }

    // ── 6. Lecture signée (variante) ────────────────────────────────────

    @GetMapping("/{id}/url")
    public ResponseEntity<String> url(@PathVariable Long id,
                                      @RequestParam(defaultValue = "APERCU") String variante) throws Exception {
        boolean staff = Roles.isStaff();
        return ResponseEntity.ok(mediaService.getSignedReadUrl(id, variante, staff));
    }

    // Mes publications (tous statuts confondus)
// ═══════════════════════════════════════════════════════════════════
    @GetMapping("/mine")
    @PreAuthorize("hasAnyAuthority('MEDIA_READ','MEDIA_WRITE','ALL')")
    @Transactional(readOnly = true)
    public Page<MediaDto> myMedias(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String statut
    ) {
        Long idActeur = CurrentActeur.requireId();
        Pageable pageable = PageRequest.of(page, Math.min(size, 100), Sort.by("creeLe").descending());

        Specification<Media> spec = (root, query, cb) -> {
            var predicates = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            predicates.add(cb.equal(root.get("idAuteur"), idActeur));
            predicates.add(cb.isNull(root.get("supprimeLe")));
            if (statut != null && !statut.isBlank()) {
                try {
                    predicates.add(cb.equal(root.get("statut"), Media.MediaStatut.valueOf(statut)));
                } catch (IllegalArgumentException ignored) { /* statut invalide : ignoré */ }
            }
            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };

        return mediaRepo.findAll(spec, pageable).map(MediaDto::from);
    }
    
    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getOne(@PathVariable Long id,
                                    @AuthenticationPrincipal Long idActeur,
                                    Authentication auth) {
        Media media = mediaRepo.findById(id).orElse(null);
        if (media == null || media.getSupprimeLe() != null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", messages.t("erreur.media.introuvable")));
        }
        if (!visible(media, idActeur, auth)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", messages.t("erreur.media.hors.perimetre")));
        }
        // Force l'initialisation des collections lazy dans la transaction
        media.getFichiers().size();
        media.getLiens().size();
        return ResponseEntity.ok(MediaDto.from(media));
    }

    // ═══════════════════════════════════════════════════════════════════

    // ── 7. Liens (many-to-many) ─────────────────────────────────────────

    @PostMapping("/{id}/liens")
    @PreAuthorize("hasAnyAuthority('MEDIA_DEPOSER','MEDIA_WRITE','ALL')")
    public MediaLien lier(@PathVariable Long id, @RequestBody MediaLien lien) {
        return mediaService.createLien(id, lien);
    }

    /**
     * Liens d'un média. Requiert une authentification (client ou staff) :
     * la route n'est plus publique. Lecture via DTO pour ne pas exposer
     * l'entité (et sa relation média) hors transaction.
     */
    @GetMapping("/{id}/liens")
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public List<MediaDto.LienDto> liens(@PathVariable Long id) {
        return mediaService.getLiens(id).stream()
                .map(l -> MediaDto.LienDto.builder()
                        .idLien(l.getIdLien())
                        .idProgramme(l.getIdProgramme())
                        .idActivite(l.getIdActivite())
                        .idGroupement(l.getIdGroupement())
                        .idLocalisation(l.getIdLocalisation())
                        .idBeneficiaire(l.getIdBeneficiaire())
                        .idValeur(l.getIdValeur())
                        .idAttribut(l.getIdAttribut())
                        .role(l.getRole())
                        .legende(l.getLegende())
                        .ordre(l.getOrdre())
                        .build())
                .toList();
    }

    // ── 8. Suppression logique ──────────────────────────────────────────

    @DeleteMapping("/{id}")
    public ResponseEntity<?> supprimer(@PathVariable Long id,
                                       @AuthenticationPrincipal Long idActeur,
                                       Authentication auth) throws Exception {
        Media media = mediaRepo.findById(id).orElse(null);
        if (media == null || media.getSupprimeLe() != null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", messages.t("erreur.media.introuvable")));
        }
        // Symétrique de MediaEditService.modifier : un contributeur ne supprime
        // que ses propres médias ; la modération (ADMIN_AUTHORITIES) supprime tout.
        boolean moderation = auth != null && auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).anyMatch(ADMIN_AUTHORITIES::contains);
        if (!moderation && (idActeur == null || !Objects.equals(media.getIdAuteur(), idActeur))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", messages.t("erreur.media.suppression.autres")));
        }
        mediaService.deleteMedia(id);
        return ResponseEntity.noContent().build();
    }
}