package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

/** Classement d'un média (1 ligne par média) : catégorie, nature, langue, mots-clés. Sans toucher à l'entité Media. */
@Entity
@Table(name = "media_classification", indexes = {
        @Index(columnList = "id_categorie"),
        @Index(columnList = "id_nature")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MediaClassification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idClassification;

    @Column(name = "id_media", nullable = false, unique = true)
    private Long idMedia;

    @Column(name = "id_categorie")
    private Long idCategorie;

    @Column(name = "id_nature")
    private Long idNature;

    @Column(length = 10)
    private String langue;

    /** Séparés par des virgules. */
    @Column(columnDefinition = "TEXT")
    private String motsCles;
}