package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "media_lien", indexes = {
        @Index(columnList = "id_media"),
        @Index(columnList = "id_programme"), @Index(columnList = "id_activite"),
        @Index(columnList = "id_attribut"), @Index(columnList = "id_valeur"),
        @Index(columnList = "id_beneficiaire"), @Index(columnList = "id_groupement"),
        @Index(columnList = "id_localisation")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MediaLien {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idLien;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_media", nullable = false)
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private Media media;

    private Long idProgramme;
    private Long idActivite;
    private Long idAttribut;
    private Long idValeur;
    private Long idBeneficiaire;
    private Long idGroupement;
    private Long idLocalisation;

    /** PHOTO_PRINCIPALE, ILLUSTRATION, COUVERTURE, PIECE_JOINTE, GALERIE... */
    private String role;
    private String legende;
    @Builder.Default
    private Integer ordre = 0;
}