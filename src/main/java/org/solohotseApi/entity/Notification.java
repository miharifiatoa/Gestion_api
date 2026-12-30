package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "notification", indexes = {
        @Index(columnList = "id_destinataire"),
        @Index(columnList = "type"),
        @Index(columnList = "priorite"),
        @Index(columnList = "lue"),
        @Index(columnList = "cree_le"),
        @Index(columnList = "id_acteur_source")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idNotification;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private Type type;

    @Column(name = "id_destinataire")
    private Long idDestinataire;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Audience audience;

    // ── Enrichissement contenu ──────────────────────────────────────────
    @Column(nullable = false, length = 200)
    private String titre;

    @Column(columnDefinition = "TEXT")
    private String message;

    /** Résumé court (max 500) pour aperçu dans les listes. */
    @Column(length = 500)
    private String apercu;

    // ── Deep-link et contexte ───────────────────────────────────────────
    @Column(length = 40)
    private String ressourceType;       // MEDIA, SERIE, COMMANDE
    private Long ressourceId;

    @Column(length = 500)
    private String lien;

    /** Slug stable côté UI pour l'icône et la couleur (ex. "media-valide"). */
    @Column(length = 40)
    private String categorie;

    // ── Métadonnées d'action ────────────────────────────────────────────
    @Column(name = "id_acteur_source")
    private Long idActeurSource;

    @Column(name = "id_acteur_destinataire_unique")
    private Long idActeurDestinataireUnique;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Priorite priorite = Priorite.NORMALE;

    @Column(nullable = false)
    @Builder.Default
    private Boolean lue = false;

    private LocalDateTime lueLe;

    @Column(nullable = false)
    @Builder.Default
    private LocalDateTime creeLe = LocalDateTime.now();

    /** Notifs de même clé lues dans une fenêtre de temps → fusionnées. */
    @Column(length = 100)
    private String cleRegroupement;

    public enum Type {
        MEDIA_SOUMIS,
        MEDIA_VALIDE,
        MEDIA_REJETE,
        MEDIA_PRET,
        MEDIA_ECHEC,
        MEDIA_SUPPRIME,
        SERIE_AJOUT,
        SERIE_CREEE,
        COMMANDE_CREEE,
        COMMANDE_PAYEE,
        COMMANDE_ANNULEE,
        SYSTEME
    }

    public enum Audience { ADMIN, TOUS }

    public enum Priorite { BASSE, NORMALE, HAUTE, URGENTE }
}