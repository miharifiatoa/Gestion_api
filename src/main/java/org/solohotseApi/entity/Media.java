package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Entity
@Table(name = "media", indexes = {
        @Index(columnList = "statut"),
        @Index(columnList = "supprime_le")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Media {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idMedia;

    @Column(nullable = false, length = 30)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private MediaType typeMedia = MediaType.PHOTO;

    @Column(nullable = false, length = 30)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private MediaStatut statut = MediaStatut.EN_ATTENTE;

    private String titre;
    @Column(columnDefinition = "TEXT")
    private String description;
    private String auteur;
    private String ayantDroit;
    private String credit;

    @Column(nullable = false)
    @Builder.Default
    private Boolean contientPersonne = false;
    @Column(nullable = false)
    @Builder.Default
    private Boolean contientMineur = false;
    @Column(nullable = false)
    @Builder.Default
    private Boolean consentement = false;

    @Column(nullable = false)
    @Builder.Default
    private Boolean estPublic = false;

    @Column(nullable = false)
    @Builder.Default
    private LocalDateTime creeLe = LocalDateTime.now();
    private LocalDateTime modifieLe;
    private LocalDateTime supprimeLe;

    @OneToMany(mappedBy = "media", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private List<MediaFichier> fichiers = new ArrayList<>();

    @OneToMany(mappedBy = "media", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private List<MediaLien> liens = new ArrayList<>();

    @Column(columnDefinition = "TEXT")
    private String texteExtrait;

    @Column(name = "id_auteur")
    private Long idAuteur;

    // ⬇️ NOUVEAU — Prix affiché (dénormalisé pour lecture rapide)
    @Column(name = "prix_base_affiche", precision = 12, scale = 2)
    private BigDecimal prixBaseAffiche;

    @Column(name = "devise_affiche", length = 3)
    private String deviseAffiche;

    @Column(name = "prix_web_affiche", precision = 12, scale = 2)
    private BigDecimal prixWebAffiche;

    @Column(name = "prix_mis_a_jour_le")
    private LocalDateTime prixMisAJourLe;

    @OneToOne(mappedBy = "media", fetch = FetchType.LAZY)
    private MediaMetadonnees metadonnees;

    // =========================================================
    // Enums internes
    // =========================================================
    public enum MediaType { PHOTO, MAGAZINE, LIVRE, RAPPORT, DOCUMENT, VIDEO, AUDIO }

    public enum MediaStatut {
        EN_ATTENTE,              // upload préparé, binaire non encore confirmé
        EN_ATTENTE_VALIDATION,   // fichier confirmé côté MinIO, en attente d'un admin
        EN_TRAITEMENT,           // validé, pipeline en cours
        PRET,                    // pipeline terminé, publiable
        ECHEC,                   // pipeline échoué
        REJETE                   // rejeté par admin OU supprimé logiquement
    }
}