package org.solohotseApi.dto.media;

import lombok.*;
import org.solohotseApi.entity.Media;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MediaDto {
    private Long idMedia;
    private String typeMedia;
    private String statut;
    private String titre;
    private String description;
    private String auteur;
    private String credit;
    private String ayantDroit;
    private Boolean contientPersonne;
    private Boolean contientMineur;
    private Boolean consentement;
    private Boolean estPublic;
    private LocalDateTime creeLe;
    private LocalDateTime modifieLe;
    private LocalDateTime supprimeLe;
    private Long idAuteur;
    private String nomAuteur;
    private String texteExtrait;
    private Double gpsLatitude;
    private Double gpsLongitude;


    // ⬇️ PRIX AFFICHÉS (dénormalisés pour lecture rapide côté client)
    private BigDecimal prix;                 // = prixWebAffiche (prix public)
    private String devise;                   // = deviseAffiche
    private BigDecimal prixBaseAffiche;
    private BigDecimal prixWebAffiche;
    private LocalDateTime prixMisAJourLe;

    private List<FichierDto> fichiers;
    private List<LienDto> liens;

    // ═══════════════════════════════════════════════════════════════════
    // Sous-DTOs
    // ═══════════════════════════════════════════════════════════════════

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class FichierDto {
        private Long idFichier;
        private String variante;
        private String cleObjet;
        private String mimeType;
        private Long tailleOctets;
        private Integer largeur;
        private Integer hauteur;
        private String blurhash;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class LienDto {
        private Long idLien;
        private Long idProgramme;
        private Long idActivite;
        private Long idGroupement;
        private Long idLocalisation;
        private Long idBeneficiaire;
        private Long idValeur;
        private Long idAttribut;
        private String role;
        private String legende;
        private Integer ordre;
    }

    // ═══════════════════════════════════════════════════════════════════
    // Mapper
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Mapper complet (interne / staff) : inclut GPS, OCR, clés de stockage et
     * indicateurs mineur/consentement.
     */
    public static MediaDto from(Media m) {
        return from(m, false);
    }

    /**
     * Mapper « vue publique » : pour les non-staff (anonyme / client), on strip
     * les données sensibles — coordonnées GPS, texte OCR, clés d'objet MinIO,
     * et les indicateurs mineur / consentement.
     */
    public static MediaDto from(Media m, boolean publicView) {
        MediaDto dto = build(m);
        if (publicView) {
            dto.setGpsLatitude(null);
            dto.setGpsLongitude(null);
            dto.setTexteExtrait(null);
            dto.setContientMineur(null);
            dto.setConsentement(null);
            if (dto.getFichiers() != null) {
                dto.getFichiers().forEach(f -> f.setCleObjet(null));
            }
        }
        return dto;
    }

    private static MediaDto build(Media m) {
        return MediaDto.builder()
                .idMedia(m.getIdMedia())
                .typeMedia(m.getTypeMedia() != null ? m.getTypeMedia().name() : null)
                .statut(m.getStatut() != null ? m.getStatut().name() : null)
                .titre(m.getTitre())
                .description(m.getDescription())
                .auteur(m.getAuteur())
                .credit(m.getCredit())
                .ayantDroit(m.getAyantDroit())
                .contientPersonne(m.getContientPersonne())
                .contientMineur(m.getContientMineur())
                .consentement(m.getConsentement())
                .estPublic(m.getEstPublic())
                .creeLe(m.getCreeLe())
                .modifieLe(m.getModifieLe())
                .supprimeLe(m.getSupprimeLe())
                .idAuteur(m.getIdAuteur())
                .nomAuteur(m.getAuteur())
                .texteExtrait(m.getTexteExtrait())
                .gpsLatitude(m.getMetadonnees() != null ? m.getMetadonnees().getGpsLatitude() : null)
                .gpsLongitude(m.getMetadonnees() != null ? m.getMetadonnees().getGpsLongitude() : null)

                // ⬇️ PRIX (dénormalisés)
                .prix(m.getPrixWebAffiche())                // prix public
                .devise(m.getDeviseAffiche())
                .prixBaseAffiche(m.getPrixBaseAffiche())
                .prixWebAffiche(m.getPrixWebAffiche())
                .prixMisAJourLe(m.getPrixMisAJourLe())

                // Fichiers
                .fichiers(m.getFichiers() != null
                        ? m.getFichiers().stream()
                        .map(f -> FichierDto.builder()
                                .idFichier(f.getIdFichier())
                                .variante(f.getVariante())
                                .cleObjet(f.getCleObjet())
                                .mimeType(f.getMimeType())
                                .tailleOctets(f.getTailleOctets())
                                .largeur(f.getLargeur())
                                .hauteur(f.getHauteur())
                                .blurhash(f.getBlurhash())
                                .build())
                        .collect(Collectors.toList())
                        : List.of())

                // Liens
                .liens(m.getLiens() != null
                        ? m.getLiens().stream()
                        .map(l -> LienDto.builder()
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
                        .collect(Collectors.toList())
                        : List.of())

                .build();
    }
}