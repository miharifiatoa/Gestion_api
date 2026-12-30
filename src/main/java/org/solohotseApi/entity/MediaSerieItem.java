package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "media_serie_item",
        uniqueConstraints = @UniqueConstraint(columnNames = {"id_serie", "id_media"}),
        indexes = {@Index(columnList = "id_serie"), @Index(columnList = "id_media")})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MediaSerieItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idItem;

    @Column(name = "id_serie", nullable = false)
    private Long idSerie;

    @Column(name = "id_media", nullable = false)
    private Long idMedia;

    /** Date de prise de vue (EXIF) ou, à défaut, date saisie / date de dépôt. */
    @Column(nullable = false)
    private LocalDateTime datePrise;

    @Column(nullable = false)
    private Integer annee;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Saison saison;

    @Column(columnDefinition = "TEXT")
    private String commentaire;

    @Column(nullable = false)
    @Builder.Default
    private Boolean estReference = false;

    /** AUTO (GPS) ou MANUEL. */
    @Column(nullable = false, length = 10)
    @Builder.Default
    private String origine = "MANUEL";

    @Column(nullable = false)
    @Builder.Default
    private LocalDateTime creeLe = LocalDateTime.now();
}