package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.audit.AuditTrailService;
import org.solohotseApi.entity.Licence;
import org.solohotseApi.entity.Media;
import org.solohotseApi.entity.Panier;
import org.solohotseApi.entity.PanierLigne;
import org.solohotseApi.repository.LicenceRepository;
import org.solohotseApi.repository.MediaRepository;
import org.solohotseApi.repository.PanierRepository;
import org.solohotseApi.security.CurrentActeur;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Panier : une ligne = (média, licence), quantité toujours 1 (licence numérique).
 * Le prix vient UNIQUEMENT de TarifService.calculer(média, licence) : statut, consentement,
 * mise en vente, licence active et coefficient y sont déjà contrôlés — source unique de vérité.
 */
@Service
@RequiredArgsConstructor
public class PanierService {

    private final PanierRepository panierRepo;
    private final MediaRepository mediaRepo;
    private final TarifService tarifService;
    private final AuditTrailService audit;
    private final LicenceRepository licenceRepository;

    // ------------------------------------------------------------------ DTO

    public record LigneDto(
            Long idLigne, Long idMedia, String titre, String licence,
            Integer quantite, BigDecimal prixUnitaire, String devise, String erreur) {}

    public record PanierDto(
            Long idPanier, List<LigneDto> lignes,
            BigDecimal total, String devise) {}

    // -------------------------------------------------------------- Lecture

    @Transactional(readOnly = true)
    public PanierDto get() {
        Long idActeur = CurrentActeur.requireId();
        Panier p = panierRepo.findByIdActeur(idActeur)
                .orElseGet(() -> Panier.builder().idActeur(idActeur).build());
        return toDto(p);
    }

    // ------------------------------------------------------------- Écriture

    @Transactional
    public PanierDto ajouter(Long idMedia, String licence) {
        Long idActeur = CurrentActeur.requireId();
        if (idMedia == null) throw new IllegalArgumentException("Média requis");
        if (licence == null || licence.isBlank()) throw new IllegalArgumentException("Licence requise");
        String code = licence.trim().toUpperCase();

        // 1) Prix + vendabilité, licence incluse (lève une exception si non vendable)
        TarifService.Prix px = tarifService.calculer(idMedia, code);

        // 2) Récupérer l'entité Licence (pour la FK)
        Licence licenceEntity = licenceRepository.findById(code)
                .orElseThrow(() -> new IllegalArgumentException("Licence inconnue : " + code));

        // 3) Panier (unique par acteur)
        Panier p = panierRepo.findByIdActeur(idActeur)
                .orElseGet(() -> panierRepo.save(Panier.builder().idActeur(idActeur).build()));

        // 4) Déjà présent (même média + même licence) : on ne double pas la ligne
        boolean dejaPresent = p.getLignes().stream()
                .anyMatch(l -> idMedia.equals(l.getIdMedia())
                        && l.getLicence() != null
                        && code.equalsIgnoreCase(l.getLicence().getCode()));
        if (dejaPresent) return toDto(p);

        // 5) Une seule devise par panier
        if (!p.getLignes().isEmpty()) {
            String devisePanier = p.getLignes().get(0).getDevise();
            if (devisePanier != null && !devisePanier.equalsIgnoreCase(px.devise())) {
                throw new IllegalStateException("Le panier contient des articles en " + devisePanier
                        + " : videz-le pour acheter en " + px.devise());
            }
        }

        PanierLigne ligne = PanierLigne.builder()
                .panier(p)
                .idMedia(idMedia)
                .licence(licenceEntity)          // ✅ objet Licence, plus String
                .quantite(1)
                .prixUnitaire(px.montant())
                .devise(px.devise())
                .build();

        p.getLignes().add(ligne);
        p.setModifieLe(LocalDateTime.now());
        panierRepo.save(p);

        audit.log("PANIER_AJOUT", "PANIER", p.getIdPanier(),
                "media=" + idMedia + ", licence=" + px.licence()
                        + ", prix=" + px.montant() + " " + px.devise());

        return toDto(p);
    }
    @Transactional
    public PanierDto retirer(Long idLigne) {
        Long idActeur = CurrentActeur.requireId();
        Panier p = panierRepo.findByIdActeur(idActeur).orElse(null);
        if (p == null) return new PanierDto(null, List.of(), BigDecimal.ZERO, null);
        p.getLignes().removeIf(l -> l.getIdLigne() != null && l.getIdLigne().equals(idLigne));
        p.setModifieLe(LocalDateTime.now());
        panierRepo.save(p);
        audit.log("PANIER_RETRAIT", "PANIER", p.getIdPanier(), "ligne=" + idLigne);
        return toDto(p);
    }

    @Transactional
    public void vider() {
        Long idActeur = CurrentActeur.requireId();
        Panier p = panierRepo.findByIdActeur(idActeur).orElse(null);
        if (p == null) return;                       // idempotent
        p.getLignes().clear();
        p.setModifieLe(LocalDateTime.now());
        panierRepo.save(p);
        audit.log("PANIER_VIDE", "PANIER", p.getIdPanier(), null);
    }

    // -------------------------------------------------------------- Interne

    /** Lecture pure : ne recalcule PAS le prix, lit le snapshot de la ligne. */
    private PanierDto toDto(Panier p) {
        // une seule requête pour tous les médias du panier (au lieu de 2 par ligne)
        Set<Long> ids = p.getLignes().stream().map(PanierLigne::getIdMedia).collect(Collectors.toSet());
        Map<Long, Media> medias = ids.isEmpty() ? Map.of()
                : mediaRepo.findAllById(ids).stream().collect(Collectors.toMap(Media::getIdMedia, m -> m));

        List<LigneDto> out = new ArrayList<>(p.getLignes().size());
        BigDecimal total = BigDecimal.ZERO;
        String devise = null;

        for (PanierLigne l : p.getLignes()) {
            Media m = medias.get(l.getIdMedia());

            // Le média peut avoir été retiré de la vente depuis l'ajout : on le signale,
            // le prix figé reste affiché mais le checkout refait la vérification.
            String erreur = null;
            if (m == null || m.getSupprimeLe() != null) {
                erreur = "Média supprimé";
            } else if (m.getStatut() != Media.MediaStatut.PRET) {
                erreur = "Média non disponible (statut " + m.getStatut() + ")";
            }

            total = total.add(l.getPrixUnitaire().multiply(BigDecimal.valueOf(l.getQuantite())));
            if (devise == null) devise = l.getDevise();

            out.add(new LigneDto(l.getIdLigne(), l.getIdMedia(), m != null ? m.getTitre() : null,
                    l.getLicence().getCode(), l.getQuantite(), l.getPrixUnitaire(), l.getDevise(), erreur));
        }
        return new PanierDto(p.getIdPanier(), out, total, devise);
    }
}