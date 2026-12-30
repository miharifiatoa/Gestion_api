package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * Métadonnées techniques d'un média, tous types confondus.
 * Pour une photo : appareil, GPS, date de prise.
 * Pour une vidéo : durée, codec, résolution, piste audio.
 * Pour un audio : durée, codec, bitrate.
 * Pour un document : nb de pages, producteur PDF.
 * Les champs non pertinents restent NULL.
 */
@Entity
@Table(name = "media_metadonnees",
        uniqueConstraints = @UniqueConstraint(columnNames = "id_media"),
        indexes = @Index(columnList = "type_media"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MediaMetadonnees {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idMetadonnees;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_media", nullable = false, unique = true)
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private Media media;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_media", nullable = false, length = 20)
    private Media.MediaType typeMedia;

    // ── Commun ────────────────────────────────────────────────────────────
    private LocalDateTime datePrise;           // date EXIF ou de création
    private String appareil;                   // modèle boîtier / smartphone / micro
    private Double gpsLatitude;
    private Double gpsLongitude;
    private Double altitude;

    // ── Photo ─────────────────────────────────────────────────────────────
    private Integer largeur;                    // pixels
    private Integer hauteur;                    // pixels
    private Integer orientationDeg;             // 0-360
    private String objectif;                   // objectif / focale
    private String exposition;                  // "1/500 f/5.6 ISO 200"

    // ── Vidéo ─────────────────────────────────────────────────────────────
    private Long dureeMs;
    private String codecVideo;                 // h264, hevc, vp9
    private String codecAudio;                 // aac, opus, mp3
    private Integer fps;
    private Long bitrateBps;

    // ── Audio ─────────────────────────────────────────────────────────────
    private Integer frequenceEchantillonnage;  // Hz (44100, 48000…)
    private Integer canaux;                    // 1 = mono, 2 = stéréo
    private String artisteAudio;
    private String albumAudio;

    // ── Document ──────────────────────────────────────────────────────────
    private Integer nombrePages;
    private String producteurPdf;              // "LibreOffice 7.4", "Word 365"…
    private String langueDocument;

    @Column(nullable = false)
    @Builder.Default
    private LocalDateTime creeLe = LocalDateTime.now();
}