package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.media.*;
import org.solohotseApi.entity.*;
import org.solohotseApi.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MediaSerieService {

    private static final Logger log = LoggerFactory.getLogger(MediaSerieService.class);

    private final MediaSerieRepository serieRepo;
    private final MediaSerieItemRepository itemRepo;
    private final MediaRepository mediaRepo;
    private final MediaFichierRepository fichierRepo;
    private final MediaMetadonneesRepository metadonneesRepo;

    // ── Lecture ──────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<MediaSerieDto> listAll() {
        Map<Long, MediaSerieItemRepository.SerieStat> stats = itemRepo.stats().stream()
                .collect(Collectors.toMap(MediaSerieItemRepository.SerieStat::getIdSerie, s -> s));

        return serieRepo.findAllByOrderByTitreAsc().stream()
                .map(s -> toDto(s, stats.get(s.getIdSerie())))
                .toList();
    }

    @Transactional(readOnly = true)
    public MediaSerieDto get(Long id) {
        MediaSerie s = serieRepo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Série introuvable : " + id));
        MediaSerieItemRepository.SerieStat stat = itemRepo.stats().stream()
                .filter(x -> x.getIdSerie().equals(id)).findFirst().orElse(null);
        return toDto(s, stat);
    }

    @Transactional(readOnly = true)
    public List<MediaSerieItemDto> items(Long idSerie) {
        return itemRepo.findByIdSerieOrderByDatePriseAsc(idSerie).stream()
                .map(this::toItemDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MediaSerieItemDto> itemsOfMedia(Long idMedia) {
        return itemRepo.findByIdMedia(idMedia).stream()
                .map(this::toItemDto)
                .toList();
    }

    // ── Écriture série ───────────────────────────────────────────────────

    @Transactional
    public MediaSerieDto create(MediaSerieWriteRequest req, String user) {
        MediaSerie s = MediaSerie.builder()
                .titre(req.getTitre().trim())
                .description(req.getDescription())
                .latitude(req.getLatitude())
                .longitude(req.getLongitude())
                .rayonM(req.getRayonM() != null ? req.getRayonM() : 50)
                .azimutDeg(req.getAzimutDeg())
                .idLocalisation(req.getIdLocalisation())
                .idProgramme(req.getIdProgramme())
                .autoRattachement(req.getAutoRattachement() == null || req.getAutoRattachement())
                .idMediaReference(req.getIdMediaReference())
                .creePar(user)
                .build();
        return toDto(serieRepo.save(s), null);
    }

    @Transactional
    public MediaSerieDto update(Long id, MediaSerieWriteRequest req) {
        MediaSerie s = serieRepo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Série introuvable : " + id));
        s.setTitre(req.getTitre().trim());
        s.setDescription(req.getDescription());
        s.setLatitude(req.getLatitude());
        s.setLongitude(req.getLongitude());
        if (req.getRayonM() != null) s.setRayonM(req.getRayonM());
        s.setAzimutDeg(req.getAzimutDeg());
        s.setIdLocalisation(req.getIdLocalisation());
        s.setIdProgramme(req.getIdProgramme());
        if (req.getAutoRattachement() != null) s.setAutoRattachement(req.getAutoRattachement());
        s.setIdMediaReference(req.getIdMediaReference());
        return toDto(serieRepo.save(s), null);
    }

    @Transactional
    public void delete(Long id) {
        itemRepo.deleteAll(itemRepo.findByIdSerieOrderByDatePriseAsc(id));
        serieRepo.deleteById(id);
    }

    // ── Écriture items ───────────────────────────────────────────────────

    @Transactional
    public MediaSerieItemDto addItem(Long idSerie, MediaSerieItemWriteRequest req, String origine) {
        MediaSerie serie = serieRepo.findById(idSerie)
                .orElseThrow(() -> new IllegalArgumentException("Série introuvable : " + idSerie));

        if (itemRepo.existsByIdSerieAndIdMedia(idSerie, req.getIdMedia())) {
            throw new IllegalArgumentException("Ce média est déjà rattaché à la série.");
        }
        Media media = mediaRepo.findById(req.getIdMedia())
                .orElseThrow(() -> new IllegalArgumentException("Média introuvable : " + req.getIdMedia()));

        LocalDateTime datePrise = req.getDatePrise();
        if (datePrise == null) {
            datePrise = metadonneesRepo.findByMedia_IdMedia(media.getIdMedia())
                    .map(MediaMetadonnees::getDatePrise)
                    .orElse(media.getCreeLe());
        }

        Saison saison = Saison.de(datePrise);
        int annee = Saison.anneeSaison(datePrise);

        MediaSerieItem item = MediaSerieItem.builder()
                .idSerie(idSerie)
                .idMedia(media.getIdMedia())
                .datePrise(datePrise)
                .annee(annee)
                .saison(saison)
                .commentaire(req.getCommentaire())
                .estReference(Boolean.TRUE.equals(req.getEstReference())
                        || (serie.getIdMediaReference() != null && serie.getIdMediaReference().equals(media.getIdMedia())))
                .origine(origine != null ? origine : "MANUEL")
                .build();

        return toItemDto(itemRepo.save(item));
    }

    @Transactional
    public void removeItem(Long idSerie, Long idMedia) {
        itemRepo.findByIdSerieOrderByDatePriseAsc(idSerie).stream()
                .filter(i -> i.getIdMedia().equals(idMedia))
                .findFirst()
                .ifPresent(itemRepo::delete);
    }

    /**
     * Rattache automatiquement une photo à toutes les séries compatibles (rayon GPS + saison pas déjà présente).
     * Appelé après upload d'une nouvelle photo.
     */
    @Transactional
    public int autoAttach(Media media) {
        MediaMetadonnees md = metadonneesRepo.findByMedia_IdMedia(media.getIdMedia()).orElse(null);
        if (md == null || md.getGpsLatitude() == null || md.getGpsLongitude() == null) return 0;

        List<MediaSerie> candidates = serieRepo.findByAutoRattachementTrueAndLatitudeNotNullAndLongitudeNotNull();
        int attached = 0;
        for (MediaSerie s : candidates) {
            double d = distanceMetres(md.getGpsLatitude(), md.getGpsLongitude(), s.getLatitude(), s.getLongitude());
            if (d > s.getRayonM()) continue;
            if (itemRepo.existsByIdSerieAndIdMedia(s.getIdSerie(), media.getIdMedia())) continue;

            LocalDateTime datePrise = md.getDatePrise() != null ? md.getDatePrise() : media.getCreeLe();
            MediaSerieItem item = MediaSerieItem.builder()
                    .idSerie(s.getIdSerie())
                    .idMedia(media.getIdMedia())
                    .datePrise(datePrise)
                    .annee(Saison.anneeSaison(datePrise))
                    .saison(Saison.de(datePrise))
                    .origine("AUTO")
                    .estReference(false)
                    .build();
            itemRepo.save(item);
            attached++;
        }
        return attached;
    }

    /**
     * Crée une série à partir d'un média existant.
     * - GPS extrait automatiquement des métadonnées EXIF (si disponible)
     * - L'image devient la référence de la série
     * - Le média est immédiatement rattaché à la série
     *
     * Le formulaire peut fournir :
     *   - titre, description, rayonM, azimutDeg, idLocalisation, idProgramme
     *   - latitude/longitude : si null → extraits du média
     */
    @Transactional
    public MediaSerieDto createFromMedia(Long idMedia, MediaSerieWriteRequest req, String user) {
        Media media = mediaRepo.findById(idMedia)
                .orElseThrow(() -> new IllegalArgumentException("Média introuvable : " + idMedia));

        // 1) Extraire le GPS des métadonnées si non fourni
        Double lat = req.getLatitude();
        Double lon = req.getLongitude();

        MediaMetadonnees md = metadonneesRepo.findByMedia_IdMedia(idMedia).orElse(null);
        if (lat == null && md != null) lat = md.getGpsLatitude();
        if (lon == null && md != null) lon = md.getGpsLongitude();

        if (lat == null || lon == null) {
            throw new IllegalStateException(
                    "Impossible de créer la série : ce média n'a pas de coordonnées GPS (EXIF). " +
                            "Saisissez-les manuellement ou choisissez une image géolocalisée."
            );
        }

        // 2) Créer la série avec l'image comme référence
        MediaSerie serie = MediaSerie.builder()
                .titre(req.getTitre() != null ? req.getTitre().trim() : (media.getTitre() != null ? media.getTitre() : "Série sans titre"))
                .description(req.getDescription() != null ? req.getDescription() : media.getDescription())
                .latitude(lat)
                .longitude(lon)
                .rayonM(req.getRayonM() != null ? req.getRayonM() : 50)
                .azimutDeg(req.getAzimutDeg())
                .idLocalisation(req.getIdLocalisation())
                .idProgramme(req.getIdProgramme())
                .autoRattachement(req.getAutoRattachement() == null || req.getAutoRattachement())
                .idMediaReference(idMedia)
                .creePar(user)
                .build();
        serie = serieRepo.save(serie);

        // 3) Rattacher immédiatement le média de référence à la série
        LocalDateTime datePrise = md != null && md.getDatePrise() != null
                ? md.getDatePrise()
                : media.getCreeLe();

        MediaSerieItem item = MediaSerieItem.builder()
                .idSerie(serie.getIdSerie())
                .idMedia(idMedia)
                .datePrise(datePrise)
                .annee(Saison.anneeSaison(datePrise))
                .saison(Saison.de(datePrise))
                .estReference(true)
                .origine("MANUEL")
                .build();
        itemRepo.save(item);

        log.info("Série #{} créée depuis média #{} (GPS: {}, {})",
                serie.getIdSerie(), idMedia, lat, lon);

        return toDto(serie, null);
    }
    // ── Helpers ──────────────────────────────────────────────────────────

    /** Distance approximative en mètres (formule de haversine). */
    private static double distanceMetres(double lat1, double lon1, double lat2, double lon2) {
        final double R = 6_371_000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }

    private MediaSerieDto toDto(MediaSerie s, MediaSerieItemRepository.SerieStat stat) {
        return MediaSerieDto.builder()
                .idSerie(s.getIdSerie())
                .titre(s.getTitre())
                .description(s.getDescription())
                .latitude(s.getLatitude())
                .longitude(s.getLongitude())
                .rayonM(s.getRayonM())
                .azimutDeg(s.getAzimutDeg())
                .idLocalisation(s.getIdLocalisation())
                .idProgramme(s.getIdProgramme())
                .autoRattachement(s.getAutoRattachement())
                .idMediaReference(s.getIdMediaReference())
                .creePar(s.getCreePar())
                .creeLe(s.getCreeLe())
                .nbItems(stat != null ? stat.getNb() : 0L)
                .debut(stat != null ? stat.getDebut() : null)
                .fin(stat != null ? stat.getFin() : null)
                .build();
    }

    private MediaSerieItemDto toItemDto(MediaSerieItem i) {
        Media m = mediaRepo.findById(i.getIdMedia()).orElse(null);
        String titre = m != null ? m.getTitre() : null;
        String cle = null;
        if (m != null) {
            cle = fichierRepo.findFirstByMedia_IdMediaAndVariante(m.getIdMedia(), MediaFichier.Variante.MINIATURE)
                    .map(MediaFichier::getCleObjet)
                    .orElseGet(() -> fichierRepo.findFirstByMedia_IdMedia(m.getIdMedia())
                            .map(MediaFichier::getCleObjet).orElse(null));
        }
        return MediaSerieItemDto.builder()
                .idItem(i.getIdItem())
                .idSerie(i.getIdSerie())
                .idMedia(i.getIdMedia())
                .mediaTitre(titre)
                .mediaCleObjet(cle)
                .datePrise(i.getDatePrise())
                .annee(i.getAnnee())
                .saison(i.getSaison().name())
                .saisonLibelle(i.getSaison().libelle())
                .commentaire(i.getCommentaire())
                .estReference(i.getEstReference())
                .origine(i.getOrigine())
                .creeLe(i.getCreeLe())
                .build();
    }
}