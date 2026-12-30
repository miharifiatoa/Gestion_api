package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.solohotseApi.entity.Licence;
import org.solohotseApi.entity.Media;
import org.solohotseApi.entity.MediaTarif;
import org.solohotseApi.entity.TarifBase;
import org.solohotseApi.repository.LicenceRepository;
import org.solohotseApi.repository.MediaRepository;
import org.solohotseApi.repository.MediaTarifRepository;
import org.solohotseApi.repository.TarifBaseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Résout et stocke le prix affiché de chaque média.
 * Appelé à chaque fois qu'un média devient PRET ou que son prix change.
 *
 * But : éviter de recalculer prix × coefficient à chaque affichage.
 *
 * ⚠️ Nécessite que l'entité {@link Media} contienne les champs :
 *   - prixBaseAffiche
 *   - deviseAffiche
 *   - prixWebAffiche
 *   - prixMisAJourLe
 * (voir migration SQL fournie précédemment)
 */
@Service
@RequiredArgsConstructor
public class MediaPriceResolver {

    private static final Logger log = LoggerFactory.getLogger(MediaPriceResolver.class);
    private static final String LICENCE_WEB = "WEB";
    private static final String DEVISE_DEFAUT = "EUR";

    private final MediaRepository mediaRepo;
    private final MediaTarifRepository tarifRepo;
    private final TarifBaseRepository tarifBaseRepo;
    private final LicenceRepository licenceRepo;

    /**
     * Résout le prix d'un média et l'écrit sur l'entité.
     * Le média doit être managé (dans une transaction).
     */
    @Transactional
    public void resolvePrix(Media media) {
        if (media == null || media.getIdMedia() == null) return;

        // 1) Prix de base + devise (MediaTarif prioritaire, sinon TarifBase du type)
        MediaTarif tarif = tarifRepo.findByIdMedia(media.getIdMedia()).orElse(null);

        BigDecimal prixBase;
        String devise;

        if (tarif != null && tarif.getPrixBase() != null) {
            prixBase = tarif.getPrixBase();
            devise = tarif.getDevise() != null ? tarif.getDevise() : DEVISE_DEFAUT;
        } else {
            TarifBase base = tarifBaseRepo.findById(media.getTypeMedia().name()).orElse(null);
            if (base == null) {
                // Aucun tarif : on efface les prix affichés
                media.setPrixBaseAffiche(null);
                media.setDeviseAffiche(null);
                media.setPrixWebAffiche(null);
                media.setPrixMisAJourLe(LocalDateTime.now());
                mediaRepo.save(media);
                log.debug("Média {} : aucun tarif base pour type {}", media.getIdMedia(), media.getTypeMedia());
                return;
            }
            prixBase = base.getPrix();
            devise = base.getDevise() != null ? base.getDevise() : DEVISE_DEFAUT;
        }

        // 2) Prix WEB = base × coefficient WEB
        BigDecimal prixWeb = null;
        Licence web = licenceRepo.findById(LICENCE_WEB).orElse(null);
        if (web != null
                && web.getCoefficient() != null
                && Boolean.TRUE.equals(web.getActif())
                && web.getCoefficient().signum() > 0) {
            prixWeb = prixBase.multiply(web.getCoefficient())
                    .setScale(2, RoundingMode.HALF_UP);
        }

        // 3) Écriture sur le média
        media.setPrixBaseAffiche(prixBase);
        media.setDeviseAffiche(devise);
        media.setPrixWebAffiche(prixWeb);
        media.setPrixMisAJourLe(LocalDateTime.now());
        mediaRepo.save(media);

        log.debug("Prix résolu média {} : base={} {}, web={} {}",
                media.getIdMedia(), prixBase, devise, prixWeb, devise);
    }

    /** Résout le prix d'un média par son ID (charge l'entité). */
    @Transactional
    public void resolvePrixById(Long idMedia) {
        mediaRepo.findById(idMedia).ifPresent(this::resolvePrix);
    }

    /**
     * Résout TOUS les médias d'un type donné.
     * À appeler quand un TarifBase change.
     */
    @Transactional
    public int resolvePrixPourType(Media.MediaType type) {
        List<Media> medias = mediaRepo.findByTypeMedia(type);
        for (Media m : medias) resolvePrix(m);
        log.info("Prix résolu pour {} médias de type {}", medias.size(), type);
        return medias.size();
    }

    /**
     * Résout TOUS les médias.
     * À appeler une fois après migration pour remplir les prix existants,
     * ou depuis l'endpoint admin `POST /api/media/resolve-prix`.
     */
    @Transactional
    public int resolveTout() {
        List<Media> all = mediaRepo.findAll();
        for (Media m : all) resolvePrix(m);
        log.info("Prix résolu pour {} médias", all.size());
        return all.size();
    }
}