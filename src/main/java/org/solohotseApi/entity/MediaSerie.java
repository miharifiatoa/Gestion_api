package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Série de suivi évolutif : un même point de vue (même lieu, même cadrage) photographié à des dates / saisons différentes.
 * Les photos qui arrivent dans le rayon du point sont rattachées automatiquement (si autoRattachement).
 */
@Entity
@Table(name = "media_serie")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MediaSerie {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idSerie;

    @Column(nullable = false, length = 200)
    private String titre;

    @Column(columnDefinition = "TEXT")
    private String description;

    /** Point de prise de vue (WGS84). */
    private Double latitude;
    private Double longitude;

    /** Tolérance de rattachement automatique, en mètres. */
    @Column(nullable = false)
    @Builder.Default
    private Integer rayonM = 50;

    /** Orientation du cadrage en degrés (0 = nord) : information pour reproduire la prise de vue. */
    private Integer azimutDeg;

    private Long idLocalisation;
    private Long idProgramme;

    @Column(nullable = false)
    @Builder.Default
    private Boolean autoRattachement = true;

    /** Photo de référence (le « cadre » à reproduire). */
    private Long idMediaReference;

    @Column(length = 100)
    private String creePar;

    @Column(nullable = false)
    @Builder.Default
    private LocalDateTime creeLe = LocalDateTime.now();
}