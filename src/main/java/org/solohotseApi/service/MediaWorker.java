package org.solohotseApi.service;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.exif.ExifSubIFDDirectory;
import com.drew.metadata.exif.GpsDirectory;
import io.minio.*;
import net.coobird.thumbnailator.Thumbnails;
import net.coobird.thumbnailator.geometry.Positions;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.solohotseApi.entity.*;
import org.solohotseApi.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.StreamSupport;

@Service
public class MediaWorker {

    private static final Logger log = LoggerFactory.getLogger(MediaWorker.class);

    // ── ClamAV ──────────────────────────────────────────────────────────
    private final boolean antivirusEnabled;
    private final String clamdSocket;

    // ── Variantes ───────────────────────────────────────────────────────
    private static final int MINIATURE_MAX_PX = 300;
    private static final int WEB_MAX_PX = 1600;
    private static final int APERCU_MAX_PX = 900;

    /** Variantes dont la présence est obligatoire avant de déclarer un média PRET. */
    private static final List<String> VARIANTES_CRITIQUES = List.of("APERCU", "MINIATURE", "WEB");

    /** Taille max acceptée pour les PDF (200 Mo). */
    private static final long PDF_MAX_BYTES = 200L * 1024 * 1024;

    // ── Dépendances ─────────────────────────────────────────────────────
    private final MinioClient minioClient;
    private final String bucketName;
    private final MediaTraitementRepository traitementRepo;
    private final MediaRepository mediaRepo;
    private final MediaFichierRepository fichierRepo;
    private final MediaMetadonneesRepository metadonneesRepo;
    private final MediaSerieService serieService;
    private final NotificationService notificationService;
    /** Transactions explicites : les @Transactional du même bean ne passent pas par le proxy. */
    private final TransactionTemplate tx;

    /** Tâches RUNNING sans évolution depuis ce délai : reprises (worker mort après réservation). */
    static final int REPRISE_MINUTES = 30;

    public MediaWorker(
            MinioClient minioClient,
            @Value("${minio.bucket}") String bucketName,
            MediaTraitementRepository traitementRepo,
            MediaRepository mediaRepo,
            MediaFichierRepository fichierRepo,
            MediaMetadonneesRepository metadonneesRepo,
            MediaSerieService serieService,
            NotificationService notificationService,
            @Value("${antivirus.enabled:true}") boolean antivirusEnabled,
            @Value("${antivirus.socket:/var/run/clamav/clamd.ctl}") String clamdSocket,
            PlatformTransactionManager txManager
    ) {
        this.minioClient = minioClient;
        this.bucketName = bucketName;
        this.traitementRepo = traitementRepo;
        this.mediaRepo = mediaRepo;
        this.fichierRepo = fichierRepo;
        this.metadonneesRepo = metadonneesRepo;
        this.serieService = serieService;
        this.notificationService = notificationService;
        this.antivirusEnabled = antivirusEnabled;
        this.clamdSocket = clamdSocket;
        this.tx = new TransactionTemplate(txManager);
    }

    /** Résultat d'un redimensionnement : bytes + dimensions réelles du fichier produit. */
    private record Resized(byte[] data, int width, int height) {}

    // ========================================================================
    // BOUCLE PRINCIPALE — consommée avec FOR UPDATE SKIP LOCKED.
    // 1. RÉSERVATION transactionnelle : les tâches passent RUNNING (persisté)
    //    AVANT tout travail → une autre instance ne les reprend pas (fini le
    //    double traitement : l'ancien code libérait le verrou SKIP LOCKED dès
    //    la fin du SELECT, avant le traitement).
    // 2. Chaque tâche a sa propre transaction (TransactionTemplate explicite —
    //    un @Transactional appelé depuis drain() ne passait PAS par le proxy,
    //    et tournait donc sans transaction).
    // 3. Les RUNNING bloqués (crash après réservation) sont repris au prochain
    //    tour (REPRISE_MINUTES).
    // ========================================================================

    @Scheduled(fixedDelay = 15_000)
    public void drain() {
        List<Long> ids = tx.execute(s -> {
            int repris = traitementRepo.reprendreLesBloques(
                    LocalDateTime.now().minusMinutes(REPRISE_MINUTES));
            if (repris > 0) log.info("MediaWorker : {} tâche(s) RUNNING bloquée(s) reprise(s)", repris);

            List<MediaTraitement> batch = traitementRepo.lockPending(3);
            batch.forEach(t -> {
                t.setStatut("RUNNING");
                t.setDemarreLe(LocalDateTime.now());
            });
            return batch.stream().map(MediaTraitement::getIdTraitement).toList();
        });
        if (ids == null || ids.isEmpty()) return;

        for (Long id : ids) {
            try {
                tx.executeWithoutResult(s -> traiterUn(id));
            } catch (Exception e) {
                log.error("Échec traitement {}", id, e);
            }
        }
    }

    /** Traite UNE tâche réservée — exécuté dans la transaction posée par drain(). */
    public void traiterUn(Long idTraitement) {
        MediaTraitement t = traitementRepo.findById(idTraitement).orElse(null);
        if (t == null) return;

        try {
            execute(t);
            t.setStatut("DONE");
        } catch (Exception e) {
            log.error("Échec traitement {} pour média {}", t.getEtape(), t.getIdMedia(), e);
            t.setStatut("FAILED");
            t.setErreur(truncate(e.getMessage(), 500));
        } finally {
            t.setTermineLe(LocalDateTime.now());
            traitementRepo.save(t);
        }
        finalizeIfDone(t.getIdMedia());
    }

    // Correctif B11 : étape inconnue = erreur, plus de DONE silencieux
    private void execute(MediaTraitement t) throws Exception {
        switch (t.getEtape()) {
            case "HASH"       -> computeHash(t.getIdMedia());
            case "ANTIVIRUS"  -> scanWithClamAV(t.getIdMedia());
            case "EXIF"       -> extractExif(t.getIdMedia());
            case "VARIANTES"  -> generateVariants(t.getIdMedia());
            case "BLURHASH"   -> computeBlurhash(t.getIdMedia());
            case "COUVERTURE" -> generatePdfCover(t.getIdMedia());
            case "TEXTE"      -> extractPdfText(t.getIdMedia());
            case "APERCU"     -> generateApercu(t.getIdMedia());
            default -> throw new IllegalStateException("Étape inconnue : " + t.getEtape());
        }
    }

    // ========================================================================
    // APERCU — Correctif B1 : dimensions + flush + filigrane sur taille fixe
    // + flatten sur fond blanc (JPEG sans transparence noire)
    // + filigrane optionnel
    // ========================================================================
    private void generateApercu(Long idMedia) throws Exception {
        MediaFichier original = fichierRepo
                .findByMedia_IdMediaAndVariante(idMedia, "ORIGINAL")
                .orElseThrow(() -> new IllegalStateException("ORIGINAL absent"));

        BufferedImage src;
        try (InputStream in = minioClient.getObject(
                GetObjectArgs.builder().bucket(bucketName).object(original.getCleObjet()).build())) {
            src = ImageIO.read(in);
        }
        if (src == null) throw new IllegalStateException("Image illisible");

        BufferedImage filigrane = null;
        try (InputStream wm = getClass().getResourceAsStream("/watermark.png")) {
            if (wm != null) filigrane = ImageIO.read(wm);
        } catch (Exception e) {
            log.warn("Filigrane illisible pour média {} : {}", idMedia, e.getMessage());
        }
        if (filigrane == null) {
            log.warn("watermark.png absent — APERCU généré SANS filigrane pour média {}", idMedia);
        }

        try {
            // 1. Redimensionner à une taille fixe (900px côté long)
            BufferedImage resized = Thumbnails.of(src)
                    .size(APERCU_MAX_PX, APERCU_MAX_PX)
                    .asBufferedImage();
            // 2. Aplatir la transparence sur fond blanc (JPEG)
            BufferedImage flattened = flattenOnWhite(resized);

            // 3. Appliquer le filigrane sur la taille finale
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            var builder = Thumbnails.of(flattened)
                    .size(flattened.getWidth(), flattened.getHeight())
                    .outputFormat("jpg")
                    .outputQuality(0.8);
            if (filigrane != null) {
                builder = builder.watermark(Positions.CENTER, filigrane, 0.25f);
            }
            builder.toOutputStream(out);

            String key = original.getCleObjet().replaceFirst("\\.[^.]+$", "") + "_apercu.jpg";
            uploadBytes(key, out.toByteArray(), "image/jpeg");

            Media media = mediaRepo.findById(idMedia).orElseThrow();
            fichierRepo.save(MediaFichier.builder()
                    .media(media)
                    .variante("APERCU")
                    .cleObjet(key)
                    .mimeType("image/jpeg")
                    .tailleOctets((long) out.size())
                    .largeur(flattened.getWidth())
                    .hauteur(flattened.getHeight())
                    .build());

            log.info("APERCU généré pour média {} ({}x{}, {}o, filigrane={})",
                    idMedia, flattened.getWidth(), flattened.getHeight(), out.size(), filigrane != null);
            resized.flush();
            flattened.flush();
        } finally {
            src.flush();
            if (filigrane != null) filigrane.flush();
        }
    }

    // ========================================================================
    // VARIANTES — Correctif B2 + B8 : dimensions réelles lues après génération
    // ========================================================================
    private void generateVariants(Long idMedia) throws Exception {
        MediaFichier original = fichierRepo
                .findByMedia_IdMediaAndVariante(idMedia, MediaFichier.Variante.ORIGINAL.name())
                .orElseThrow(() -> new IllegalStateException("ORIGINAL absent"));

        BufferedImage source;
        try (InputStream in = minioClient.getObject(
                GetObjectArgs.builder().bucket(bucketName).object(original.getCleObjet()).build())) {
            source = ImageIO.read(in);
        }
        if (source == null) {
            throw new IllegalStateException("Image illisible (format non supporté par ImageIO)");
        }

        try {
            Resized mini = resizeToBytes(source, MINIATURE_MAX_PX, "jpg", 0.82f);
            Resized web  = resizeToBytes(source, WEB_MAX_PX, "jpg", 0.88f);

            String baseKey = original.getCleObjet().replaceFirst("\\.[^.]+$", "");
            String miniKey = baseKey + "_miniature.jpg";
            String webKey  = baseKey + "_web.jpg";

            uploadBytes(miniKey, mini.data(), "image/jpeg");
            uploadBytes(webKey,  web.data(),  "image/jpeg");

            Media media = mediaRepo.findById(idMedia)
                    .orElseThrow(() -> new IllegalStateException("Média absent"));

            fichierRepo.save(MediaFichier.builder()
                    .media(media).variante(MediaFichier.Variante.MINIATURE.name())
                    .cleObjet(miniKey).mimeType("image/jpeg").tailleOctets((long) mini.data().length)
                    .largeur(mini.width()).hauteur(mini.height())
                    .build());

            fichierRepo.save(MediaFichier.builder()
                    .media(media).variante(MediaFichier.Variante.WEB.name())
                    .cleObjet(webKey).mimeType("image/jpeg").tailleOctets((long) web.data().length)
                    .largeur(web.width()).hauteur(web.height())
                    .build());

            log.info("Variantes générées pour média {} : miniature={}x{} ({}o), web={}x{} ({}o)",
                    idMedia, mini.width(), mini.height(), mini.data().length,
                    web.width(), web.height(), web.data().length);
        } finally {
            source.flush();
        }
    }

    private Resized resizeToBytes(BufferedImage source, int maxPx, String format, float quality)
            throws IOException {
        int w = source.getWidth(), h = source.getHeight();
        int nw, nh;
        if (w >= h) { nw = maxPx; nh = (int) Math.round(h * (double) maxPx / w); }
        else        { nh = maxPx; nw = (int) Math.round(w * (double) maxPx / h); }
        if (w <= maxPx && h <= maxPx) { nw = w; nh = h; }

        BufferedImage flattened = flattenOnWhite(source);
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            Thumbnails.of(flattened)
                    .size(nw, nh)
                    .outputFormat(format)
                    .outputQuality(quality)
                    .toOutputStream(baos);

            byte[] data = baos.toByteArray();
            // Correctif B2/B8 : lire les dimensions réelles du fichier généré
            BufferedImage check = ImageIO.read(new ByteArrayInputStream(data));
            int rw = check != null ? check.getWidth()  : nw;
            int rh = check != null ? check.getHeight() : nh;
            if (check != null) check.flush();
            return new Resized(data, rw, rh);
        } finally {
            flattened.flush();
        }
    }

    // ========================================================================
    // TEXT / PDF COVER — Correctif B7 : un seul loadPDF ; B13 : garde-fou taille
    // ========================================================================
    private void extractPdfText(Long idMedia) throws Exception {
        MediaFichier original = fichierRepo
                .findByMedia_IdMediaAndVariante(idMedia, "ORIGINAL")
                .orElseThrow(() -> new IllegalStateException("ORIGINAL absent"));

        Media media = mediaRepo.findById(idMedia).orElseThrow();

        long taille = original.getTailleOctets() != null ? original.getTailleOctets() : 0;
        if (taille > PDF_MAX_BYTES) {
            throw new IllegalStateException("PDF trop volumineux : " + taille + " octets");
        }

        byte[] pdfBytes;
        try (InputStream in = minioClient.getObject(
                GetObjectArgs.builder().bucket(bucketName).object(original.getCleObjet()).build())) {
            pdfBytes = in.readAllBytes();
        }

        String texte;
        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            texte = stripper.getText(doc);
        }

        if (texte != null && texte.length() > 100_000) {
            texte = texte.substring(0, 100_000);
        }

        media.setTexteExtrait(texte);
        media.setModifieLe(LocalDateTime.now());
        mediaRepo.save(media);

        log.info("Texte extrait pour média {} : {} caractères",
                idMedia, texte != null ? texte.length() : 0);
    }

    private void generatePdfCover(Long idMedia) throws Exception {
        MediaFichier original = fichierRepo
                .findByMedia_IdMediaAndVariante(idMedia, "ORIGINAL")
                .orElseThrow(() -> new IllegalStateException("ORIGINAL absent"));

        Media media = mediaRepo.findById(idMedia).orElseThrow();

        long taille = original.getTailleOctets() != null ? original.getTailleOctets() : 0;
        if (taille > PDF_MAX_BYTES) {
            throw new IllegalStateException("PDF trop volumineux : " + taille + " octets");
        }

        byte[] pdfBytes;
        try (InputStream in = minioClient.getObject(
                GetObjectArgs.builder().bucket(bucketName).object(original.getCleObjet()).build())) {
            pdfBytes = in.readAllBytes();
        }

        BufferedImage cover;
        int pageCount;
        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            pageCount = doc.getNumberOfPages();
            if (pageCount == 0) throw new IllegalStateException("PDF sans page");
            PDFRenderer renderer = new PDFRenderer(doc);
            cover = renderer.renderImageWithDPI(0, 150);
        }

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(cover, "jpg", baos);
        byte[] coverBytes = baos.toByteArray();

        String baseKey = original.getCleObjet().replaceFirst("\\.[^.]+$", "");
        String coverKey = baseKey + "_couverture.jpg";
        uploadBytes(coverKey, coverBytes, "image/jpeg");

        fichierRepo.save(MediaFichier.builder()
                .media(media).variante(MediaFichier.Variante.COUVERTURE.name())
                .cleObjet(coverKey).mimeType("image/jpeg").tailleOctets((long) coverBytes.length)
                .largeur(cover.getWidth()).hauteur(cover.getHeight())
                .build());

        MediaMetadonnees md = metadonneesRepo.findByMedia_IdMedia(idMedia)
                .orElseGet(() -> MediaMetadonnees.builder()
                        .media(media).typeMedia(media.getTypeMedia()).build());
        md.setNombrePages(pageCount);
        metadonneesRepo.save(md);

        log.info("Couverture PDF générée pour média {} ({}x{}, {} pages)",
                idMedia, cover.getWidth(), cover.getHeight(), pageCount);
    }

    // ========================================================================
    // BLURHASH — Correctif B9 : préserver le ratio
    // ========================================================================
    private void computeBlurhash(Long idMedia) throws Exception {
        MediaFichier original = fichierRepo
                .findByMedia_IdMediaAndVariante(idMedia, "ORIGINAL")
                .orElseThrow(() -> new IllegalStateException("ORIGINAL absent"));

        try (InputStream in = minioClient.getObject(
                GetObjectArgs.builder().bucket(bucketName).object(original.getCleObjet()).build())) {

            BufferedImage img = ImageIO.read(in);
            if (img == null) throw new IllegalStateException("Image illisible");

            try {
                int w = img.getWidth();
                int h = img.getHeight();
                int sw = w >= h ? 32 : Math.max(8, (int) Math.round(32.0 * w / h));
                int sh = h >= w ? 32 : Math.max(8, (int) Math.round(32.0 * h / w));

                BufferedImage small = Thumbnails.of(img).size(sw, sh).asBufferedImage();
                String hash = com.vanniktech.blurhash.BlurHash.INSTANCE.encode(small, 4, 3);
                small.flush();

                original.setBlurhash(hash);
                fichierRepo.save(original);
                log.info("BlurHash média {} : {}", idMedia, hash);
            } finally {
                img.flush();
            }
        }
    }

    // ========================================================================
    // ANTIVIRUS — Correctifs B5 (removeObject try/catch) + B6 (lecture !-1)
    // ========================================================================
    private void scanWithClamAV(Long idMedia) throws Exception {
        if (!antivirusEnabled) {
            log.warn("Antivirus désactivé : média {} NON scanné", idMedia);
            return;
        }
        MediaFichier original = fichierRepo
                .findByMedia_IdMediaAndVariante(idMedia, MediaFichier.Variante.ORIGINAL.name())
                .orElseThrow(() -> new IllegalStateException("ORIGINAL absent"));

        String verdict;
        try (InputStream in = minioClient.getObject(
                GetObjectArgs.builder().bucket(bucketName).object(original.getCleObjet()).build())) {
            verdict = clamdInstream(in);
        }

        if (verdict.endsWith("FOUND")) {
            try {
                minioClient.removeObject(RemoveObjectArgs.builder()
                        .bucket(bucketName).object(original.getCleObjet()).build());
            } catch (Exception rmEx) {
                log.error("Échec suppression fichier infecté média {} : {}", idMedia, rmEx.getMessage());
                // TODO alerte admin — le fichier reste en place, à nettoyer manuellement
            }
            mediaRepo.findById(idMedia).ifPresent(m -> {
                m.setStatut(Media.MediaStatut.REJETE);
                m.setModifieLe(LocalDateTime.now());
                mediaRepo.save(m);
            });
            throw new SecurityException("Fichier infecté détecté par ClamAV : " + verdict);
        }
        if (!verdict.endsWith("OK")) {
            throw new IllegalStateException("Réponse ClamAV inattendue : " + verdict);
        }
        log.info("ClamAV : média {} propre", idMedia);
    }

    private String clamdInstream(InputStream fileStream) throws IOException {
        var addr = java.net.UnixDomainSocketAddress.of(clamdSocket);
        try (var channel = java.nio.channels.SocketChannel.open(java.net.StandardProtocolFamily.UNIX)) {
            channel.connect(addr);
            OutputStream out = java.nio.channels.Channels.newOutputStream(channel);
            InputStream in = java.nio.channels.Channels.newInputStream(channel);

            out.write("zINSTREAM\0".getBytes(StandardCharsets.US_ASCII));
            byte[] buf = new byte[1024 * 1024];
            int n;
            while ((n = fileStream.read(buf)) > 0) {
                out.write(intToBytes(n));
                out.write(buf, 0, n);
            }
            out.write(intToBytes(0));
            out.flush();

            ByteArrayOutputStream resp = new ByteArrayOutputStream();
            int b;
            while ((b = in.read()) != -1) resp.write(b);   // ← corrigé : -1
            return resp.toString(StandardCharsets.US_ASCII).trim();
        }
    }

    private static byte[] intToBytes(int v) {
        return new byte[]{(byte) (v >> 24), (byte) (v >> 16), (byte) (v >> 8), (byte) v};
    }

    // ========================================================================
    // EXIF — extraction via metadata-extractor
    // ========================================================================
    private void extractExif(Long idMedia) throws Exception {
        MediaFichier original = fichierRepo
                .findByMedia_IdMediaAndVariante(idMedia, MediaFichier.Variante.ORIGINAL.name())
                .orElseThrow(() -> new IllegalStateException("ORIGINAL absent"));

        Media media = mediaRepo.findById(idMedia)
                .orElseThrow(() -> new IllegalStateException("Média absent"));

        MediaMetadonnees md = metadonneesRepo.findByMedia_IdMedia(idMedia)
                .orElseGet(() -> MediaMetadonnees.builder()
                        .media(media)
                        .typeMedia(media.getTypeMedia())
                        .build());

        if (media.getTypeMedia() == Media.MediaType.PHOTO) {
            try (InputStream in = minioClient.getObject(
                    GetObjectArgs.builder().bucket(bucketName).object(original.getCleObjet()).build())) {

                Metadata metadata = ImageMetadataReader.readMetadata(in);
                long directoryCount = StreamSupport.stream(metadata.getDirectories().spliterator(), false).count();
                log.info("EXIF média {} : {} directory(ies) lues", idMedia, directoryCount);

                ExifSubIFDDirectory subIfd = metadata.getFirstDirectoryOfType(ExifSubIFDDirectory.class);
                if (subIfd != null) {
                    Date d = subIfd.getDateOriginal();
                    if (d == null) d = subIfd.getDateDigitized();
                    if (d == null) d = subIfd.getDate(ExifSubIFDDirectory.TAG_DATETIME);
                    if (d != null) {
                        md.setDatePrise(LocalDateTime.ofInstant(d.toInstant(), ZoneId.systemDefault()));
                        log.debug("EXIF média {} : date={}", idMedia, md.getDatePrise());
                    } else {
                        log.info("EXIF média {} : aucune date de prise", idMedia);
                    }
                }

                GpsDirectory gps = metadata.getFirstDirectoryOfType(GpsDirectory.class);
                if (gps != null) {
                    var geo = gps.getGeoLocation();
                    if (geo != null && !geo.isZero()) {
                        md.setGpsLatitude(geo.getLatitude());
                        md.setGpsLongitude(geo.getLongitude());
                        log.info("EXIF média {} : GPS={}/{}", idMedia, geo.getLatitude(), geo.getLongitude());
                    } else {
                        log.warn("EXIF média {} : GpsDirectory présente mais GeoLocation nulle/invalide", idMedia);
                    }
                } else {
                    log.info("EXIF média {} : pas de GpsDirectory (image sans GPS)", idMedia);
                }

                ExifIFD0Directory ifd0 = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
                if (ifd0 != null) {
                    String make  = ifd0.getString(ExifIFD0Directory.TAG_MAKE);
                    String model = ifd0.getString(ExifIFD0Directory.TAG_MODEL);
                    String appareil;
                    if (make != null && model != null
                            && !model.toLowerCase().contains(make.toLowerCase())) {
                        appareil = make.trim() + " " + model.trim();
                    } else {
                        appareil = (model != null ? model : make);
                    }
                    if (appareil != null && !appareil.isBlank()) {
                        md.setAppareil(appareil.trim());
                    }
                }
            } catch (Exception e) {
                log.warn("EXIF illisible pour média {} : {}", idMedia, e.getMessage());
            }
        } else {
            log.info("Média {} de type {} : EXIF non applicable", idMedia, media.getTypeMedia());
        }

        // Dimensions via ImageIO (fiable pour tous formats)
        try (InputStream in2 = minioClient.getObject(
                GetObjectArgs.builder().bucket(bucketName).object(original.getCleObjet()).build())) {
            BufferedImage img = ImageIO.read(in2);
            if (img != null) {
                md.setLargeur(img.getWidth());
                md.setHauteur(img.getHeight());
                if (original.getLargeur() == null) original.setLargeur(img.getWidth());
                if (original.getHauteur() == null) original.setHauteur(img.getHeight());
                fichierRepo.save(original);
                img.flush();
                log.debug("Dimensions média {} : {}x{}", idMedia, md.getLargeur(), md.getHauteur());
            }
        } catch (Exception ignore) {
            // Pas une image (PDF, vidéo, audio) — dimensions inconnues
        }

        metadonneesRepo.save(md);
        log.info("Métadonnées enregistrées pour média {} : date={}, gps={}/{}, appareil={}, dim={}x{}",
                idMedia, md.getDatePrise(), md.getGpsLatitude(), md.getGpsLongitude(),
                md.getAppareil(), md.getLargeur(), md.getHauteur());
    }

    // ========================================================================
    // HASH SHA-256
    // ========================================================================
    private void computeHash(Long idMedia) throws Exception {
        MediaFichier orig = fichierRepo
                .findByMedia_IdMediaAndVariante(idMedia, MediaFichier.Variante.ORIGINAL.name())
                .orElseThrow(() -> new IllegalStateException("ORIGINAL absent"));

        try (InputStream in = minioClient.getObject(
                GetObjectArgs.builder().bucket(bucketName).object(orig.getCleObjet()).build())) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            String hex = HexFormat.of().formatHex(md.digest());
            orig.setHashSha256(hex);
            fichierRepo.save(orig);
            log.info("SHA-256 média {} : {}", idMedia, hex);
        }
    }

    // ========================================================================
    // FINALISATION — Correctif B4 : vérifier les variantes critiques
    // ========================================================================
    private void finalizeIfDone(Long idMedia) {
        long restantes = traitementRepo.countByIdMediaAndStatutIn(idMedia, List.of("PENDING", "RUNNING"));
        if (restantes > 0) return;

        // Vérifier que les variantes critiques existent avant de déclarer PRET
        List<String> manquantes = VARIANTES_CRITIQUES.stream()
                .filter(v -> fichierRepo.findByMedia_IdMediaAndVariante(idMedia, v).isEmpty())
                .toList();

        if (!manquantes.isEmpty()) {
            log.warn("Média {} : variantes manquantes {} → statut ECHEC", idMedia, manquantes);
            mediaRepo.findById(idMedia).ifPresent(m -> {
                m.setStatut(Media.MediaStatut.ECHEC);
                m.setModifieLe(LocalDateTime.now());
                mediaRepo.save(m);
                notificationService.mediaEchec(m, manquantes.size());
            });
            return;
        }

        long echecs = traitementRepo.countByIdMediaAndStatutIn(idMedia, List.of("FAILED"));

        mediaRepo.findById(idMedia).ifPresent(m -> {
            if (m.getStatut() == Media.MediaStatut.REJETE) return;

            Media.MediaStatut nouveauStatut = (echecs > 0)
                    ? Media.MediaStatut.ECHEC
                    : Media.MediaStatut.PRET;
            m.setStatut(nouveauStatut);
            m.setModifieLe(LocalDateTime.now());
            mediaRepo.save(m);

            if (nouveauStatut == Media.MediaStatut.PRET && m.getTypeMedia() == Media.MediaType.PHOTO) {
                try {
                    int attached = serieService.autoAttach(m);
                    if (attached > 0) {
                        log.info("Média {} rattaché automatiquement à {} série(s)", idMedia, attached);
                    }
                } catch (Exception e) {
                    log.warn("Rattachement série échoué pour média #{} : {}", idMedia, e.getMessage());
                }
            }

            if (nouveauStatut == Media.MediaStatut.PRET) {
                notificationService.mediaPret(m);
            } else {
                notificationService.mediaEchec(m, (int) echecs);
            }
        });
    }

    // ========================================================================
    // HELPERS
    // ========================================================================

    /** Aplatit la transparence sur fond blanc (indispensable pour JPEG). */
    private static BufferedImage flattenOnWhite(BufferedImage src) {
        BufferedImage rgb = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return rgb;
    }

    /** Upload d'un tableau de bytes vers MinIO. */
    private void uploadBytes(String key, byte[] data, String contentType) throws Exception {
        try (ByteArrayInputStream in = new ByteArrayInputStream(data)) {
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucketName).object(key)
                    .stream(in, data.length, -1)
                    .contentType(contentType)
                    .build());
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}