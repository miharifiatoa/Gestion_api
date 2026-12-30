package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Code OTP (One-Time Password) envoyé par email pour la connexion client.
 *
 * <p><b>Cycle de vie :</b></p>
 * <ol>
 *   <li>Client saisit son email → création (utilise=false, expireLe=now+10min)</li>
 *   <li>Client reçoit le code par email</li>
 *   <li>Client saisit le code → si valide ET non utilisé ET non expiré → utilise=true</li>
 *   <li>Code utilisé, expiré ou verrouillé → refusé</li>
 * </ol>
 *
 * <p><b>Sécurité :</b></p>
 * <ul>
 *   <li>Code stocké <b>hashé</b> (SHA-256) — jamais en clair en base</li>
 *   <li>Usage unique ({@code utilise=true} après succès)</li>
 *   <li>Expiration courte (10 min par défaut)</li>
 *   <li>Nombre max de tentatives (5 par défaut)</li>
 *   <li>Rate limiting par email + IP (via {@link OtpRepository})</li>
 * </ul>
 */
@Entity
@Table(
        name = "otp_connexion",
        indexes = {
                @Index(name = "idx_otp_email_cree", columnList = "email, creeLe"),
                @Index(name = "idx_otp_email_utilise", columnList = "email, utilise, expireLe"),
                @Index(name = "idx_otp_expire", columnList = "expireLe"),
                @Index(name = "idx_otp_ip_cree", columnList = "ipHash, creeLe")
        }
)
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class OtpConnexion {

    /* ═══════════════════════════ Constantes ═══════════════════════════ */

    /** Durée de validité par défaut (10 minutes). */
    public static final Duration DUREE_VALIDITE = Duration.ofMinutes(10);

    /** Nombre maximum de tentatives de vérification. */
    public static final int MAX_TENTATIVES = 5;

    /** Nombre maximum de demandes par email par heure. */
    public static final int MAX_DEMANDES_PAR_EMAIL = 5;

    /** Nombre maximum de demandes par IP par heure. */
    public static final int MAX_DEMANDES_PAR_IP = 10;

    /* ═══════════════════════════ Champs ═══════════════════════════ */

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Email du client (destinataire du code). */
    @Column(nullable = false, length = 255)
    private String email;

    /** Nom affiché dans l'email (optionnel). */
    @Column(length = 120)
    private String nom;

    /**
     * Code <b>hashé</b> en SHA-256 (hexadécimal 64 caractères).
     * Le code en clair n'est jamais persisté.
     */
    @Column(nullable = false, length = 64)
    private String codeHash;

    /**
     * IP hashée en SHA-256 (hexadécimal 64 caractères).
     * On hash pour éviter de stocker des IP en clair (RGPD).
     */
    @Column(length = 64)
    private String ipHash;

    /** Date/heure de création. */
    @Column(nullable = false)
    @Builder.Default
    private LocalDateTime creeLe = LocalDateTime.now();

    /** Date/heure d'expiration. */
    @Column(nullable = false)
    private LocalDateTime expireLe;

    /** Nombre de tentatives de vérification effectuées. */
    @Column(nullable = false)
    @Builder.Default
    private int tentatives = 0;

    /** True si le code a déjà été consommé (usage unique). */
    @Column(nullable = false)
    @Builder.Default
    private boolean utilise = false;

    /* ═══════════════════════════ Cycle de vie JPA ═══════════════════════════ */

    /**
     * Initialise {@code expireLe} si non fourni.
     * Permet un builder qui ne prend que l'email et le codeHash.
     */
    @PrePersist
    void avantInsertion() {
        if (expireLe == null) {
            expireLe = LocalDateTime.now().plus(DUREE_VALIDITE);
        }
        if (creeLe == null) {
            creeLe = LocalDateTime.now();
        }
    }

    /* ═══════════════════════════ Helpers métier ═══════════════════════════ */

    /**
     * True si le code peut encore être utilisé :
     * <ul>
     *   <li>Non utilisé</li>
     *   <li>Non expiré</li>
     *   <li>Tentatives &lt; {@link #MAX_TENTATIVES}</li>
     * </ul>
     */
    public boolean estValide() {
        return !utilise
                && LocalDateTime.now().isBefore(expireLe)
                && tentatives < MAX_TENTATIVES;
    }

    /** True si le code est expiré (peu importe l'état d'utilisation). */
    public boolean estExpire() {
        return LocalDateTime.now().isAfter(expireLe);
    }

    /** True si le code est verrouillé (trop de tentatives). */
    public boolean estVerrouille() {
        return tentatives >= MAX_TENTATIVES;
    }

    /** True si le code est encore actif (valide et récent). */
    public boolean estActif() {
        return estValide();
    }

    /** Incrémente le compteur de tentatives. */
    public void incrementerTentatives() {
        this.tentatives++;
    }

    /** Marque le code comme consommé (usage unique). */
    public void marquerUtilise() {
        this.utilise = true;
    }

    /** Révoque le code immédiatement (ex. sur nouvelle demande). */
    public void revoquer() {
        this.utilise = true;
        this.expireLe = LocalDateTime.now();
    }

    /** Secondes restantes avant expiration (0 si expiré). */
    public long secondesRestantes() {
        long s = Duration.between(LocalDateTime.now(), expireLe).getSeconds();
        return Math.max(0, s);
    }
}