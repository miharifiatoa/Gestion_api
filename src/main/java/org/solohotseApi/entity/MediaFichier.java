package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "media_fichier", indexes = @Index(columnList = "id_media"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MediaFichier {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idFichier;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_media", nullable = false)
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private Media media;

    /** ORIGINAL, MINIATURE, WEB, COUVERTURE, APERCU (filigrané, public) */
    @Column(nullable = false, length = 20)
    private String variante;

    @Column(nullable = false, unique = true)
    private String cleObjet;

    @Column(nullable = false)
    private String mimeType;
    private Long tailleOctets;

    private Integer largeur;
    private Integer hauteur;

    @Column(length = 64)
    private String hashSha256;

    @Column(length = 64)
    private String blurhash;

    public enum Variante { ORIGINAL, MINIATURE, WEB, COUVERTURE, APERCU }
}