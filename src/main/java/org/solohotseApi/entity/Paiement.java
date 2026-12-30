package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "paiement",
        indexes = { @Index(columnList = "statut, fournisseur, cree_le"), @Index(columnList = "id_commande") },
        uniqueConstraints = {
                @UniqueConstraint(columnNames = {"fournisseur", "ref_externe"}),
                @UniqueConstraint(columnNames = {"id_commande", "idempotency_key"})
        })
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Paiement {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idPaiement;

    @Column(name = "id_commande", nullable = false)
    private Long idCommande;

    @Column(name = "id_acteur", nullable = false)
    private Long idActeur;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Fournisseur fournisseur;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Statut statut = Statut.INITIE;

    /** payment_id (carte) ou order_id (PayPal) renvoye par PRIPEO */
    @Column(name = "ref_externe")
    private String refExterne;

    /** transaction_id PayPal : permet le rapprochement serveur (montant reel capture) */
    @Column(name = "ref_transaction")
    private String refTransaction;

    @Column(name = "idempotency_key", length = 64)
    private String idempotencyKey;

    /** Montant REELLEMENT debite (apres conversion eventuelle vers EUR/USD) */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal montant;

    @Column(nullable = false, length = 3)
    private String devise;

    /** Montant et devise de la commande d'origine (renseignes si une conversion a eu lieu) */
    @Column(name = "montant_commande", precision = 12, scale = 2)
    private BigDecimal montantCommande;

    @Column(name = "devise_commande", length = 3)
    private String deviseCommande;

    @Column(precision = 12, scale = 2)
    private BigDecimal commission;

    /** client_secret Stripe : efface a la confirmation */
    private String secretClient;

    @Column(length = 1000)
    private String urlApprobation;

    @Column(length = 500)
    private String erreur;

    @Column(name = "cree_le", nullable = false)
    @Builder.Default
    private LocalDateTime creeLe = LocalDateTime.now();

    private LocalDateTime confirmeLe;

    public enum Fournisseur { CARTE, PAYPAL }

    public enum Statut { INITIE, EN_ATTENTE, CONFIRME, ECHEC, EXPIRE, REMBOURSE, ANOMALIE }
}