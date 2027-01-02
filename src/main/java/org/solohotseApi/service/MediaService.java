    package org.solohotseApi.service;
    
    import io.minio.*;
    import io.minio.http.Method;
    import io.minio.messages.DeleteError;
    import io.minio.messages.DeleteObject;
    import org.apache.tika.Tika;
    import org.slf4j.Logger;
    import org.slf4j.LoggerFactory;
    import org.solohotseApi.entity.*;
    import org.solohotseApi.repository.*;
    import org.solohotseApi.security.CurrentActeur;
    import org.springframework.beans.factory.annotation.Value;
    import org.springframework.http.HttpStatus;
    import org.springframework.security.core.Authentication;
    import org.springframework.security.core.context.SecurityContextHolder;
    import org.springframework.stereotype.Service;
    import org.springframework.transaction.annotation.Transactional;
    import org.springframework.web.server.ResponseStatusException;
    
    import java.io.InputStream;
    import java.time.LocalDateTime;
    import java.util.*;
    import java.util.concurrent.TimeUnit;
    
    @Service
    public class MediaService {
    
        private static final Logger log = LoggerFactory.getLogger(MediaService.class);
        private static final Set<String> VARIANTES_PUBLIQUES = Set.of("APERCU", "MINIATURE", "COUVERTURE");
    
        private final MinioClient minioClient;
        private final String bucketName;
        private final int signedUrlMinutes;
        /** Plafond de taille d'upload en octets (app.upload.max-size-mb). */
        private final long maxSizeOctets;
        private final Tika tika = new Tika();
    
        private final MediaRepository mediaRepo;
        private final MediaFichierRepository fichierRepo;
        private final MediaLienRepository lienRepo;
        private final MediaTraitementRepository traitementRepo;
        private final NotificationService notificationService;
        private final MediaMetadonneesRepository metadonneesRepo;
        private final org.solohotseApi.i18n.Messages messages;
    
        public MediaService(
                MinioClient minioClient,
                @Value("${minio.bucket}") String bucketName,
                @Value("${minio.signed-url-expiry-minutes:15}") int signedUrlMinutes,
                @Value("${app.upload.max-size-mb:50}") int maxSizeMb,
                MediaRepository mediaRepo,
                MediaFichierRepository fichierRepo,
                MediaLienRepository lienRepo,
                MediaTraitementRepository traitementRepo,
                NotificationService notificationService,
                MediaMetadonneesRepository metadonneesRepo,
                org.solohotseApi.i18n.Messages messages
        ) {
            this.minioClient = minioClient;
            this.bucketName = bucketName;
            this.signedUrlMinutes = signedUrlMinutes;
            this.maxSizeOctets = maxSizeMb * 1024L * 1024L;
            this.mediaRepo = mediaRepo;
            this.fichierRepo = fichierRepo;
            this.lienRepo = lienRepo;
            this.traitementRepo = traitementRepo;
            this.notificationService = notificationService;
            this.metadonneesRepo = metadonneesRepo;
            this.messages = messages;
        }
    
        // ========================================================================
        // 1. PRÉPARATION DU DÉPÔT
        // ========================================================================
        @Transactional
        public PresignedUpload prepareUpload(String originalFilename, String mimeDeclared, Long tailleOctets,
                                             String titre, String description) throws Exception {
            // Plafond serveur : l'upload part en PUT présigné direct vers MinIO,
            // la limite multipart du servlet ne s'applique jamais ici.
            if (tailleOctets != null && tailleOctets > maxSizeOctets) {
                throw new IllegalArgumentException(
                        messages.t("erreur.media.fichier.trop.volumineux", maxSizeOctets / (1024 * 1024)));
            }
            String extension = getExtension(originalFilename);
            String objectKey = "media/" + UUID.randomUUID() + (extension.isEmpty() ? "" : "." + extension);
    
            Media media = mediaRepo.save(Media.builder()
                    .typeMedia(guessType(mimeDeclared))
                    .statut(Media.MediaStatut.EN_ATTENTE)
                    .titre(clean(titre))
                    .description(clean(description))
                    .idAuteur(CurrentActeur.requireId())
                    .auteur(currentUsername())
                    .build());
    
            MediaFichier fichier = fichierRepo.save(MediaFichier.builder()
                    .media(media)
                    .variante(MediaFichier.Variante.ORIGINAL.name())
                    .cleObjet(objectKey)
                    .mimeType(mimeDeclared != null ? mimeDeclared : "application/octet-stream")
                    .tailleOctets(tailleOctets)
                    .build());
    
            String url = minioClient.getPresignedObjectUrl(
                    GetPresignedObjectUrlArgs.builder()
                            .method(Method.PUT)
                            .bucket(bucketName)
                            .object(objectKey)
                            .expiry(signedUrlMinutes, TimeUnit.MINUTES)
                            .build()
            );
    
            return new PresignedUpload(media.getIdMedia(), fichier.getIdFichier(), objectKey, url, signedUrlMinutes * 60);
        }
    
        // ========================================================================
        // 2. CONFIRMATION DU DÉPÔT
        // ========================================================================
        @Transactional
        public void confirmUpload(Long idMedia) throws Exception {
            Media media = mediaRepo.findById(idMedia)
                    .orElseThrow(() -> new IllegalArgumentException(messages.t("erreur.media.introuvable.id", idMedia)));

            // Garde de transition (409) : re-confirmer un média déjà soumis, en
            // traitement ou déjà publié écraserait le statut et re-notifierait
            // les administrateurs. REJETE et ECHEC restent re-confirables (rework).
            Media.MediaStatut statutActuel = media.getStatut();
            if (statutActuel == Media.MediaStatut.EN_ATTENTE_VALIDATION
                    || statutActuel == Media.MediaStatut.EN_TRAITEMENT
                    || statutActuel == Media.MediaStatut.PRET) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        messages.t("erreur.media.confirmation.deja.soumis"));
            }
    
            MediaFichier original = fichierRepo.findByMedia_IdMediaAndVariante(idMedia, MediaFichier.Variante.ORIGINAL.name())
                    .orElseThrow(() -> new IllegalStateException("Fichier ORIGINAL absent pour le média " + idMedia));
    
            // 1) Vérifier l'existence côté MinIO
            StatObjectResponse stat = minioClient.statObject(
                    StatObjectArgs.builder().bucket(bucketName).object(original.getCleObjet()).build()
            );
            original.setTailleOctets(stat.size());

            // Plafond vérifié sur la taille RÉELLE (la taille déclarée peut mentir)
            if (stat.size() > maxSizeOctets) {
                minioClient.removeObject(
                        RemoveObjectArgs.builder().bucket(bucketName).object(original.getCleObjet()).build()
                );
                media.setStatut(Media.MediaStatut.REJETE);
                media.setModifieLe(LocalDateTime.now());
                mediaRepo.save(media);
                notificationService.mediaRejete(media, null,
                        messages.t("erreur.media.fichier.trop.volumineux", maxSizeOctets / (1024 * 1024)));
                throw new SecurityException(
                        messages.t("erreur.media.fichier.trop.volumineux", maxSizeOctets / (1024 * 1024)));
            }
    
            // 2) Validation du vrai type via Tika
            String detected;
            try (InputStream in = minioClient.getObject(
                    GetObjectArgs.builder().bucket(bucketName).object(original.getCleObjet()).build())) {
                detected = tika.detect(in);
            }
    
            if (!isAllowedMime(detected)) {
                minioClient.removeObject(
                        RemoveObjectArgs.builder().bucket(bucketName).object(original.getCleObjet()).build()
                );
                media.setStatut(Media.MediaStatut.REJETE);
                media.setModifieLe(LocalDateTime.now());
                mediaRepo.save(media);
    
                // ⬇️ Utilise la fabrique typée (idAdmin = null : rejet technique, pas par un admin)
                notificationService.mediaRejete(media, null, "Type non autorisé : " + detected);
    
                throw new SecurityException("Type de fichier non autorisé : " + detected);
            }
            original.setMimeType(detected);
    
            // 3) NE PAS ENFILER LES TRAITEMENTS — attente validation admin
            media.setStatut(Media.MediaStatut.EN_ATTENTE_VALIDATION);
            media.setModifieLe(LocalDateTime.now());
            fichierRepo.save(original);
            mediaRepo.save(media);
    
            // 4) Notifier les administrateurs
            notificationService.mediaSoumis(media, media.getAuteur());
    
            log.info("Média {} confirmé côté MinIO, en attente de validation admin.", idMedia);
        }
    
        // ========================================================================
        // 2 bis. VALIDATION ADMIN — enfile enfin le pipeline
        // ========================================================================
        @Transactional
        public void validerMedia(Long idMedia, Long idAdmin, String commentaire) {
            Media media = mediaRepo.findById(idMedia)
                    .orElseThrow(() -> new IllegalArgumentException(messages.t("erreur.media.introuvable.id", idMedia)));
    
            if (media.getStatut() != Media.MediaStatut.EN_ATTENTE_VALIDATION) {
                throw new IllegalStateException(
                        messages.t("erreur.media.validation.statut", media.getStatut()));
            }
    
            MediaFichier original = fichierRepo.findByMedia_IdMediaAndVariante(idMedia, MediaFichier.Variante.ORIGINAL.name())
                    .orElseThrow(() -> new IllegalStateException("Fichier ORIGINAL absent"));
            String detected = original.getMimeType();
    
            // Enfiler les traitements
            List<String> etapes = new ArrayList<>(List.of("HASH", "ANTIVIRUS"));
            if (detected != null && detected.startsWith("image/")) {
                etapes.add("EXIF");
                etapes.add("VARIANTES");
                etapes.add("APERCU");
                etapes.add("BLURHASH");
            } else if ("application/pdf".equals(detected)) {
                etapes.add("COUVERTURE");
                etapes.add("TEXTE");
            } else if (detected != null && detected.startsWith("video/")) {
                etapes.add("POSTER");
                etapes.add("DUREE");
            } else if (detected != null && detected.startsWith("audio/")) {
                etapes.add("DUREE");
            }
    
            for (String e : etapes) {
                traitementRepo.save(MediaTraitement.builder().idMedia(idMedia).etape(e).build());
            }
    
            media.setStatut(Media.MediaStatut.EN_TRAITEMENT);
            media.setModifieLe(LocalDateTime.now());
            mediaRepo.save(media);
    
            // ⬇️ Fabrique typée
            notificationService.mediaValide(media, idAdmin, commentaire);
    
            log.info("Média {} validé par admin {} — pipeline enfilé ({} étapes).", idMedia, idAdmin, etapes.size());
        }
    
        // ========================================================================
        // 2 ter. REJET ADMIN
        // ========================================================================
        @Transactional
        public void rejeterMedia(Long idMedia, Long idAdmin, String motif) {
            Media media = mediaRepo.findById(idMedia)
                    .orElseThrow(() -> new IllegalArgumentException(messages.t("erreur.media.introuvable.id", idMedia)));
    
            if (media.getStatut() != Media.MediaStatut.EN_ATTENTE_VALIDATION) {
                throw new IllegalStateException(
                        messages.t("erreur.media.validation.statut", media.getStatut()));
            }
    
            media.setStatut(Media.MediaStatut.REJETE);
            media.setModifieLe(LocalDateTime.now());
            mediaRepo.save(media);
    
            // ⬇️ Fabrique typée
            notificationService.mediaRejete(media, idAdmin, motif);
    
            log.info("Média {} rejeté par admin {} — motif : {}", idMedia, idAdmin, motif);
        }
    
        // ========================================================================
        // 3. URL DE LECTURE SIGNÉE
        // ========================================================================
        @Transactional(readOnly = true)
        public String getSignedReadUrl(Long idMedia, String variante) throws Exception {
            String v = (variante == null || variante.isBlank())
                    ? MediaFichier.Variante.WEB.name()
                    : variante.toUpperCase();
    
            MediaFichier f = fichierRepo.findByMedia_IdMediaAndVariante(idMedia, v)
                    .or(() -> fichierRepo.findByMedia_IdMediaAndVariante(idMedia, MediaFichier.Variante.ORIGINAL.name()))
                    .orElseThrow(() -> new IllegalStateException("Aucun fichier pour le média " + idMedia));
    
            return minioClient.getPresignedObjectUrl(
                    GetPresignedObjectUrlArgs.builder()
                            .method(Method.GET)
                            .bucket(bucketName)
                            .object(f.getCleObjet())
                            .expiry(signedUrlMinutes, TimeUnit.MINUTES)
                            .build()
            );
        }
    
        // ========================================================================
        // 4. LIENS
        // ========================================================================
        @Transactional
        public MediaLien createLien(Long idMedia, MediaLien lien) {
            Media media = mediaRepo.findById(idMedia)
                    .orElseThrow(() -> new IllegalArgumentException(messages.t("erreur.media.introuvable.id", idMedia)));
            int nb = numNonNuls(lien);
            if (nb != 1) {
                throw new IllegalArgumentException(
                        messages.t("erreur.media.lien.cible.unique"));
            }
            lien.setIdLien(null);
            lien.setMedia(media);
            if (lien.getOrdre() == null) lien.setOrdre(0);
            return lienRepo.save(lien);
        }
    
        @Transactional(readOnly = true)
        public List<MediaLien> getLiens(Long idMedia) {
            return lienRepo.findByMedia_IdMedia(idMedia);
        }
    
        // ========================================================================
        // 5. SUPPRESSION
        // ========================================================================
        @Transactional
        public void deleteMedia(Long idMedia) throws Exception {
            Media media = mediaRepo.findById(idMedia)
                    .orElseThrow(() -> new IllegalArgumentException(messages.t("erreur.media.introuvable.id", idMedia)));
    
            List<MediaFichier> fichiers = fichierRepo.findByMedia_IdMedia(idMedia);
            Set<String> keys = new HashSet<>();
            fichiers.forEach(f -> keys.add(f.getCleObjet()));
    
            for (MediaFichier f : fichiers) {
                if (MediaFichier.Variante.ORIGINAL.name().equals(f.getVariante())) {
                    String base = f.getCleObjet().replaceFirst("\\.[^.]+$", "");
                    keys.add(base + "_miniature.jpg");
                    keys.add(base + "_web.jpg");
                    keys.add(base + "_couverture.jpg");
                }
            }
            List<DeleteObject> objects = keys.stream().map(DeleteObject::new).toList();
            Iterable<Result<DeleteError>> results = minioClient.removeObjects(
                    RemoveObjectsArgs.builder().bucket(bucketName).objects(objects).build());
            for (Result<DeleteError> r : results) {
                DeleteError err = r.get();
                log.warn("Échec suppression {} : {}", err.objectName(), err.message());
            }
    
            media.setSupprimeLe(LocalDateTime.now());
            media.setStatut(Media.MediaStatut.REJETE);
            mediaRepo.save(media);
    
            // ⬇️ Fabrique typée (idAdmin = null si suppression par l'auteur lui-même)
            notificationService.mediaSupprime(media, null);
    
            log.info("Média {} supprimé ({} clés MinIO traitées)", idMedia, keys.size());
        }
    
        // ========================================================================
        // Helpers
        // ========================================================================
        private static String clean(String s) {
            return (s == null || s.isBlank()) ? null : s.trim();
        }
    
        private static String currentUsername() {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            return (auth != null && auth.isAuthenticated()) ? auth.getName() : null;
        }
    
        private static String getExtension(String filename) {
            if (filename == null) return "";
            int dot = filename.lastIndexOf('.');
            return (dot > 0 && dot < filename.length() - 1) ? filename.substring(dot + 1).toLowerCase() : "";
        }
    
        private static Media.MediaType guessType(String mime) {
            if (mime == null) return Media.MediaType.DOCUMENT;
            if (mime.startsWith("image/")) return Media.MediaType.PHOTO;
            if (mime.startsWith("video/")) return Media.MediaType.VIDEO;
            if (mime.startsWith("audio/")) return Media.MediaType.AUDIO;
            if (mime.equals("application/pdf")) return Media.MediaType.DOCUMENT;
            return Media.MediaType.DOCUMENT;
        }
    
        private static boolean isAllowedMime(String mime) {
            if (mime == null) return false;
            if (mime.contains("svg")) return false;
            return mime.startsWith("image/")
                    || mime.equals("application/pdf")
                    || mime.startsWith("video/")
                    || mime.startsWith("audio/");
        }
    
        private static int numNonNuls(MediaLien l) {
            int n = 0;
            if (l.getIdProgramme() != null) n++;
            if (l.getIdActivite() != null) n++;
            if (l.getIdAttribut() != null) n++;
            if (l.getIdValeur() != null) n++;
            if (l.getIdBeneficiaire() != null) n++;
            if (l.getIdGroupement() != null) n++;
            if (l.getIdLocalisation() != null) n++;
            return n;
        }
    
        /**
         * URL de lecture publique (visiteur) ou privée (staff/acheteur).
         * - Visiteur (staff=false) : uniquement APERCU / MINIATURE / COUVERTURE, et statut PRET.
         * - Staff : toutes les variantes + fallback ORIGINAL.
         */
        @Transactional(readOnly = true)
        public String getSignedReadUrl(Long idMedia, String variante, boolean staff) throws Exception {
            Media m = mediaRepo.findById(idMedia)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    
            String v = (variante == null || variante.isBlank()) ? "APERCU" : variante.toUpperCase();
    
            if (!staff) {
                if (m.getSupprimeLe() != null || m.getStatut() != Media.MediaStatut.PRET) {
                    throw new ResponseStatusException(HttpStatus.NOT_FOUND);
                }
                if (!VARIANTES_PUBLIQUES.contains(v)) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, messages.t("erreur.media.variante.reservee"));
                }
            }
    
            MediaFichier f = fichierRepo.findByMedia_IdMediaAndVariante(idMedia, v)
                    .or(() -> fichierRepo.findByMedia_IdMediaAndVariante(idMedia, staff ? "ORIGINAL" : "MINIATURE"))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    
            return presign(f.getCleObjet(), signedUrlMinutes, null);
        }
    
        /** Téléchargement payant : lien court, forcé en pièce jointe. */
        @Transactional(readOnly = true)
        public String getSignedDownloadUrl(Long idMedia, String variante) throws Exception {
            MediaFichier f = fichierRepo.findByMedia_IdMediaAndVariante(idMedia, variante.toUpperCase())
                    .or(() -> fichierRepo.findByMedia_IdMediaAndVariante(idMedia, "ORIGINAL"))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    
            return presign(f.getCleObjet(), 5, Map.of("response-content-disposition", "attachment"));
        }
    
        private String presign(String key, int minutes, Map<String, String> extra) throws Exception {
            var b = GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(bucketName)
                    .object(key)
                    .expiry(minutes, TimeUnit.MINUTES);
            if (extra != null) b.extraQueryParams(extra);
            return minioClient.getPresignedObjectUrl(b.build());
        }
    
        public record PresignedUpload(Long idMedia, Long idFichier, String objectKey, String url, int expiresInSeconds) {}
    }