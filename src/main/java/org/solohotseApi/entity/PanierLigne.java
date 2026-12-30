package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "panier_ligne",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_panier_ligne_panier_media_licence",
                columnNames = {"id_panier", "id_media", "code_licence"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PanierLigne {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idLigne;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_panier", nullable = false)
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private Panier panier;

    @Column(name = "id_media", nullable = false)
    private Long idMedia;

    /**
     * Licence associée à cette ligne (ORIGINAL, WEB, PRINT, EXCLUSIVE…).
     * La FK pointe sur licence.code (PK String).
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "code_licence", nullable = false, referencedColumnName = "code")
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private Licence licence;

    @Column(nullable = false) @Builder.Default
    private Integer quantite = 1;

    @Column(name = "prix_unitaire", nullable = false, precision = 12, scale = 2)
    private BigDecimal prixUnitaire;              // figé à l'ajout

    @Column(nullable = false, length = 3) @Builder.Default
    private String devise = "EUR";

    @Builder.Default
    private LocalDateTime ajouteLe = LocalDateTime.now();
}