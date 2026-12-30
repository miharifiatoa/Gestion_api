package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

/**
 * Journal d'audit (append-only : @Immutable => Hibernate n'émet jamais d'UPDATE).
 * Colonnes existantes conservées : acteur, action, entite, idEntite, details, creeLe.
 * Nouvelles colonnes (nullable, donc compatibles avec les lignes existantes) : idActeur, adresseIp, userAgent, succes.
 */
@Entity
@Immutable
@Table(name = "journal_audit", indexes = {
        @Index(columnList = "creeLe"), @Index(columnList = "entite, idEntite"), @Index(columnList = "acteur")})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JournalAudit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY) private Long idLog;
    @Column(length = 100) private String acteur;                       // nom d'utilisateur
    @Column(nullable = false, length = 50) private String action;      // CREATE, READ, UPDATE, DELETE, LOGIN_ECHEC, TARIF_FIXE, PAIEMENT_CONFIRME…
    @Column(nullable = false, length = 50) private String entite;      // MEDIA, PANIER, COMMANDE, ACTEUR…
    private Long idEntite;
    @Column(columnDefinition = "TEXT") private String details;         // URI, remarques... jamais de mot de passe / token
    @Builder.Default private LocalDateTime creeLe = LocalDateTime.now();

    // ---- nouveaux champs ----
    private Long idActeur;
    @Column(length = 45) private String adresseIp;
    @Column(length = 255) private String userAgent;
    @Column(columnDefinition = "boolean default true") @Builder.Default private Boolean succes = true;
}
