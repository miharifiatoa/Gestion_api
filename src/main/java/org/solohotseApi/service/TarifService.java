package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.solohotseApi.audit.AuditTrailService;
import org.solohotseApi.entity.*;
import org.solohotseApi.repository.*;
import org.solohotseApi.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.solohotseApi.dto.media.MediaTarifDto;

@Service
@RequiredArgsConstructor
public class TarifService {

    private static final Logger log = LoggerFactory.getLogger(TarifService.class);

    private final MediaRepository mediaRepo;
    private final MediaTarifRepository mediaTarifRepo;
    private final MediaTarifHistoriqueRepository histoRepo;
    private final TarifBaseRepository tarifBaseRepo;
    private final LicenceRepository licenceRepo;
    private final AuditTrailService audit;
    private final MediaPriceResolver priceResolver;   // ⬅️ NOUVEAU

    public record Prix(BigDecimal montant, String devise, String licence) {}

    /** Devises acceptées et plafond de prix par devise (l'ariary vaut ~1/5000 d'euro : un plafond unique à 100 000 bloquerait MGA). */
    private static final Map<String, BigDecimal> PLAFOND = Map.of(
            "EUR", new BigDecimal("100000"),
            "USD", new BigDecimal("100000"),
            "MGA", new BigDecimal("500000000"));
    private static final String DEVISE_DEFAUT = "EUR";

    private static String devise(String d) {
        String v = d.trim().toUpperCase();
        if (!PLAFOND.containsKey(v)) throw new IllegalArgumentException("Devise non supportée : " + d + " (EUR, USD, MGA)");
        return v;
    }

    private static BigDecimal prix(BigDecimal p, String devise) {
        if (p == null) throw new IllegalArgumentException("Prix requis");
        if (p.signum() < 0) throw new IllegalArgumentException("Le prix ne peut pas être négatif");
        if (p.compareTo(PLAFOND.get(devise)) > 0)
            throw new IllegalArgumentException("Prix trop élevé (max " + PLAFOND.get(devise).toPlainString() + " " + devise + ")");
        return p.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Recalcule le prix affiché d'un média sans faire échouer la transaction appelante.
     * Les prix dénormalisés (Media.prixWebAffiche, prixBaseAffiche, deviseAffiche) servent
     * au catalogue public pour éviter de recalculer base × coefficient à chaque affichage.
     */
    private void resoudrePrix(Long idMedia) {
        try {
            priceResolver.resolvePrixById(idMedia);
        } catch (Exception e) {
            log.warn("Résolution prix échouée pour média #{} : {}", idMedia, e.getMessage());
        }
    }

    /** Recalcule les prix de tous les médias d'un type. */
    private void resoudrePrixType(String type) {
        try {
            Media.MediaType mt = Media.MediaType.valueOf(type);
            priceResolver.resolvePrixPourType(mt);
        } catch (Exception e) {
            log.warn("Résolution prix pour type {} échouée : {}", type, e.getMessage());
        }
    }

    // ------------------------------------------------------------------ calcul

    @Transactional(readOnly = true)
    public Prix calculer(Long idMedia, String codeLicence) {
        if (codeLicence == null || codeLicence.isBlank()) throw new IllegalArgumentException("Licence requise");
        Media m = mediaRepo.findById(idMedia)
                .orElseThrow(() -> new IllegalArgumentException("Média introuvable : " + idMedia));
        if (m.getStatut() != Media.MediaStatut.PRET || m.getSupprimeLe() != null)
            throw new IllegalStateException("Média non disponible à la vente");
        if ((Boolean.TRUE.equals(m.getContientPersonne()) || Boolean.TRUE.equals(m.getContientMineur()))
                && !Boolean.TRUE.equals(m.getConsentement()))
            throw new IllegalStateException("Consentement manquant : vente impossible");

        Licence lic = licenceRepo.findById(codeLicence.trim().toUpperCase())
                .filter(l -> Boolean.TRUE.equals(l.getActif()))
                .orElseThrow(() -> new IllegalArgumentException("Licence inconnue : " + codeLicence));
        if (lic.getCoefficient() == null || lic.getCoefficient().signum() <= 0)
            throw new IllegalStateException("Coefficient invalide pour la licence " + lic.getCode());

        Optional<MediaTarif> surcharge = mediaTarifRepo.findByIdMedia(idMedia);
        if (surcharge.isPresent() && !Boolean.TRUE.equals(surcharge.get().getEnVente()))
            throw new IllegalStateException("Média retiré de la vente");

        BigDecimal base;
        String devise;
        if (surcharge.isPresent()) {
            base = surcharge.get().getPrixBase();
            devise = surcharge.get().getDevise();
        } else {
            TarifBase tb = tarifBaseRepo.findById(m.getTypeMedia().name())
                    .orElseThrow(() -> new IllegalStateException("Aucun tarif pour " + m.getTypeMedia()));
            base = tb.getPrix();
            devise = tb.getDevise();
        }
        if (base == null || devise == null) throw new IllegalStateException("Tarif incomplet pour ce média");
        return new Prix(base.multiply(lic.getCoefficient()).setScale(2, RoundingMode.HALF_UP),
                devise, lic.getCode());
    }

    // ------------------------------------------------------------------ écriture

    /**
     * Fixe le prix d'un média.
     * Le prix affiché (dénormalisé) est recalculé après la sauvegarde.
     */
    @Transactional
    public MediaTarif fixer(Long idMedia, BigDecimal prix, String devise, Boolean enVente) {
        Media m = mediaRepo.findById(idMedia).orElseThrow(() -> new IllegalArgumentException("Média introuvable"));
        String par = SecurityUtils.requireUsername();

        MediaTarif t = mediaTarifRepo.findByIdMedia(idMedia)
                .orElseGet(() -> MediaTarif.builder().idMedia(idMedia).build());
        BigDecimal ancien = t.getPrixBase();

        // devise : celle demandée, sinon celle du tarif existant, sinon celle du tarif du type, sinon EUR
        String dev;
        if (devise != null && !devise.isBlank()) dev = devise(devise);
        else if (t.getDevise() != null) dev = devise(t.getDevise());
        else dev = devise(tarifBaseRepo.findById(m.getTypeMedia().name())
                    .map(TarifBase::getDevise).orElse(DEVISE_DEFAUT));

        t.setPrixBase(prix(prix, dev));
        t.setDevise(dev);
        if (enVente != null) t.setEnVente(enVente);
        else if (t.getEnVente() == null) t.setEnVente(true);
        t.setFixePar(par);
        t.setModifieLe(LocalDateTime.now());
        MediaTarif saved = mediaTarifRepo.save(t);

        if (ancien == null || ancien.compareTo(saved.getPrixBase()) != 0) {
            histoRepo.save(MediaTarifHistorique.builder()
                    .idMedia(idMedia)
                    .ancienPrix(ancien)
                    .nouveauPrix(saved.getPrixBase())
                    .devise(dev)
                    .modifiePar(par)
                    .build());
        }

        // ⬇️ NOUVEAU — recalculer le prix affiché (prixBaseAffiche, prixWebAffiche, deviseAffiche)
        resoudrePrix(idMedia);

        audit.log("TARIF_FIXE", "MEDIA", idMedia,
                "prix=" + saved.getPrixBase() + " " + dev + ", enVente=" + saved.getEnVente());
        return saved;
    }

    /**
     * Supprime le prix spécifique du média → il reprend le tarif de son type.
     * Le média peut être retiré de la vente : dans ce cas, enVente est préservé.
     */
    @Transactional
    public void retablirTarifBase(Long idMedia) {
        MediaTarif t = mediaTarifRepo.findByIdMedia(idMedia).orElse(null);
        if (t == null) return;                                    // déjà au tarif du type

        Media m = mediaRepo.findById(idMedia)
                .orElseThrow(() -> new IllegalArgumentException("Média introuvable"));
        TarifBase tb = tarifBaseRepo.findById(m.getTypeMedia().name())
                .orElseThrow(() -> new IllegalStateException("Aucun tarif pour " + m.getTypeMedia()));
        String par = SecurityUtils.requireUsername();

        histoRepo.save(MediaTarifHistorique.builder()
                .idMedia(idMedia)
                .ancienPrix(t.getPrixBase())
                .nouveauPrix(tb.getPrix())
                .devise(tb.getDevise())
                .modifiePar(par)
                .build());

        mediaTarifRepo.delete(t);

        // ⬇️ NOUVEAU — recalculer le prix affiché (retour au tarif du type)
        resoudrePrix(idMedia);

        audit.log("TARIF_RETABLI", "MEDIA", idMedia,
                "retour au tarif " + m.getTypeMedia() + " = " + tb.getPrix() + " " + tb.getDevise());
    }

    /**
     * Retire de la vente (ex. après achat d'une licence exclusive).
     * Le prix affiché est recalculé pour refléter le retrait.
     */
    @Transactional
    public void retirerDeLaVente(Long idMedia, String raison) {
        MediaTarif t = mediaTarifRepo.findByIdMedia(idMedia).orElseGet(() -> {
            Media m = mediaRepo.findById(idMedia).orElseThrow();
            TarifBase tb = tarifBaseRepo.findById(m.getTypeMedia().name()).orElseThrow();
            return MediaTarif.builder()
                    .idMedia(idMedia)
                    .prixBase(tb.getPrix())
                    .devise(tb.getDevise())
                    .build();
        });
        t.setEnVente(false);
        t.setModifieLe(LocalDateTime.now());
        mediaTarifRepo.save(t);

        // ⬇️ NOUVEAU — reflète le retrait dans prixWebAffiche
        resoudrePrix(idMedia);

        audit.log("RETRAIT_VENTE", "MEDIA", idMedia, raison);
    }

    /** Remet en vente un média précédemment retiré. */
    @Transactional
    public void remettreEnVente(Long idMedia) {
        MediaTarif t = mediaTarifRepo.findByIdMedia(idMedia)
                .orElseThrow(() -> new IllegalStateException("Aucun tarif pour ce média"));
        if (Boolean.TRUE.equals(t.getEnVente())) return;          // déjà en vente
        t.setEnVente(true);
        t.setModifieLe(LocalDateTime.now());
        mediaTarifRepo.save(t);

        // ⬇️ NOUVEAU
        resoudrePrix(idMedia);

        audit.log("MISE_EN_VENTE", "MEDIA", idMedia, "média remis en vente");
    }

    // ------------------------------------------------------------------ lecture

    @Transactional(readOnly = true)
    public List<Licence> licences() {
        return licenceRepo.findByActifTrue();
    }

    @Transactional(readOnly = true)
    public List<TarifBase> grille() {
        return tarifBaseRepo.findAll();
    }

    @Transactional(readOnly = true)
    public List<MediaTarifHistorique> historique(Long idMedia) {
        return histoRepo.findByIdMediaOrderByModifieLeDesc(idMedia);
    }

    @Transactional(readOnly = true)
    public Optional<MediaTarifDto> getTarif(Long idMedia) {
        return mediaTarifRepo.findByIdMedia(idMedia).map(MediaTarifDto::from);
    }

    // ------------------------------------------------------------------ grille

    @Transactional
    public TarifBase fixerBase(String type, BigDecimal prix, String devise) {
        String t = type == null ? "" : type.trim().toUpperCase();
        try {
            Media.MediaType.valueOf(t);                         // évite les types inexistants
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Type de média inconnu : " + type);
        }

        TarifBase tb = tarifBaseRepo.findById(t).orElse(TarifBase.builder().typeMedia(t).build());
        String dev = (devise != null && !devise.isBlank()) ? devise(devise)
                : tb.getDevise() != null ? devise(tb.getDevise()) : DEVISE_DEFAUT;
        tb.setPrix(prix(prix, dev));
        tb.setDevise(dev);
        TarifBase saved = tarifBaseRepo.save(tb);

        // ⬇️ NOUVEAU — recalculer tous les médias du type
        resoudrePrixType(t);

        audit.log("TARIF_BASE_FIXE", "TARIF_BASE", null, t + "=" + saved.getPrix() + " " + saved.getDevise());
        return saved;
    }
}