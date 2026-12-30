package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * File d'attente persistante pour l'envoi d'emails asynchrones.
 *
 * <p><b>Cycle de vie :</b></p>
 * <pre>
 *   PENDING ──► SENT        (envoi réussi)
 *      │
 *      └──► PENDING (retry)  (échec, < MAX_TENTATIVES)
 *      │
 *      └──► FAILED           (échec, >= MAX_TENTATIVES)
 * </pre>
 *
 * <p><b>Garanties :</b></p>
 * <ul>
 *   <li>Persistance en base → survit à un redémarrage</li>
 *   <li>Retry automatique avec backoff exponentiel (1m, 2m, 4m, 8m, 16m…)</li>
 *   <li>Verrouillage concurrent via {@code SELECT … FOR UPDATE SKIP LOCKED}</li>
 *   <li>Limite de tentatives → évite les boucles infinies</li>
 * </ul>
 */
@Entity
@Table(
        name = "email_outbox",
        indexes = {
                @Index(name = "idx_outbox_statut_prochain", columnList = "statut, prochainEssai"),
                @Index(name = "idx_outbox_cree_le", columnList = "creeLe"),
                @Index(name = "idx_outbox_destinataire", columnList = "destinataire")
        }
)
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class EmailOutbox {

    /* ═══════════════════════════ Constantes ═══════════════════════════ */

    public static final String STATUT_PENDING = "PENDING";
    public static final String STATUT_SENT   = "SENT";
    public static final String STATUT_FAILED = "FAILED";

    /** Nombre maximum de tentatives avant passage définitif à FAILED. */
    public static final int MAX_TENTATIVES = 5;

    /** Délai initial avant le premier retry (1 minute). */
    public static final Duration BACKOFF_INITIAL = Duration.ofMinutes(1);

    /** Facteur multiplicateur pour le backoff exponentiel. */
    public static final int BACKOFF_FACTEUR = 2;

    /** Longueur maximale du champ erreur (tronqué côté service). */
    public static final int MAX_ERREUR_LENGTH = 500;

    /* ═══════════════════════════ Champs ═══════════════════════════ */

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Adresse email du destinataire. */
    @Column(nullable = false, length = 255)
    private String destinataire;

    /** Sujet de l'email. */
    @Column(nullable = false, length = 500)
    private String sujet;

    /** Corps HTML ou texte. */
    @Column(columnDefinition = "TEXT", nullable = false)
    private String corps;

    /** Statut : PENDING, SENT, FAILED. */
    @Column(nullable = false, length = 20)
    @Builder.Default
    private String statut = STATUT_PENDING;

    /** Nombre de tentatives effectuées. */
    @Column(nullable = false)
    @Builder.Default
    private int tentatives = 0;

    /** Date/heure du prochain essai (backoff exponentiel). */
    @Column(nullable = false)
    @Builder.Default
    private LocalDateTime prochainEssai = LocalDateTime.now();

    /** Date/heure de création. */
    @Column(nullable = false)
    @Builder.Default
    private LocalDateTime creeLe = LocalDateTime.now();

    /** Date/heure d'envoi réussi (null tant que non envoyé). */
    private LocalDateTime envoyeLe;

    /** Message d'erreur de la dernière tentative (tronqué à 500 car.). */
    @Column(length = MAX_ERREUR_LENGTH)
    private String erreur;

    /* ═══════════════════════════ Cycle de vie JPA ═══════════════════════════ */

    @PrePersist
    void avantInsertion() {
        if (statut == null || statut.isBlank()) {
            statut = STATUT_PENDING;
        }
        if (creeLe == null) {
            creeLe = LocalDateTime.now();
        }
        if (prochainEssai == null) {
            prochainEssai = creeLe;
        }
    }

    /* ═══════════════════════════ Helpers métier ═══════════════════════════ */

    /** True si l'email est prêt à être envoyé (PENDING et échéance atteinte). */
    public boolean estPret() {
        return STATUT_PENDING.equals(statut)
                && !LocalDateTime.now().isBefore(prochainEssai);
    }

    /** True si l'email est en attente (PENDING, peu importe l'échéance). */
    public boolean estEnAttente() {
        return STATUT_PENDING.equals(statut);
    }

    /** True si l'email a été envoyé avec succès. */
    public boolean estEnvoye() {
        return STATUT_SENT.equals(statut);
    }

    /** True si l'email a épuisé ses tentatives (FAILED). */
    public boolean estEchec() {
        return STATUT_FAILED.equals(statut);
    }

    /** True si l'email peut encore être retenté. */
    public boolean peutRetenter() {
        return STATUT_PENDING.equals(statut) && tentatives < MAX_TENTATIVES;
    }

    /**
     * Marque l'email comme envoyé avec succès.
     * Appelé par le worker après confirmation du SMTP.
     */
    public void marquerEnvoye() {
        this.statut = STATUT_SENT;
        this.envoyeLe = LocalDateTime.now();
        this.erreur = null;
    }

    /**
     * Marque une tentative échouée.
     * - Incrémente le compteur
     * - Calcule le prochain essai (backoff exponentiel)
     * - Passe à FAILED si MAX_TENTATIVES atteint
     *
     * @param cause message d'erreur (sera tronqué à 500 car.)
     */
    public void marquerEchec(String cause) {
        this.tentatives++;
        this.erreur = tronquer(cause, MAX_ERREUR_LENGTH);

        if (this.tentatives >= MAX_TENTATIVES) {
            this.statut = STATUT_FAILED;
            this.prochainEssai = LocalDateTime.now();
        } else {
            this.statut = STATUT_PENDING;
            this.prochainEssai = LocalDateTime.now().plus(backoff());
        }
    }

    /**
     * Calcule le délai avant le prochain essai.
     * Backoff exponentiel : 1m × 2^(tentatives - 1)
     * → tentatives=1 : 1m, tentatives=2 : 2m, tentatives=3 : 4m, tentatives=4 : 8m
     */
    public Duration backoff() {
        long multiplicateur = (long) Math.pow(BACKOFF_FACTEUR, Math.max(0, tentatives - 1));
        return BACKOFF_INITIAL.multipliedBy(multiplicateur);
    }

    /** Tronque une chaîne à {@code max} caractères. */
    private static String tronquer(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}