package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * Vocabulaire contrôlé pour grouper les médias.
 * Axe CATEGORIE = domaine thématique (Agronomie, Socio-culturel…) ; axe NATURE = ce que montre le média (Paysage, Portrait, Faune…).
 */
@Entity
@Table(name = "media_taxon", uniqueConstraints = @UniqueConstraint(columnNames = {"axe", "code"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MediaTaxon {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idTaxon;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Axe axe;

    @Column(nullable = false, length = 60)
    private String code;

    @Column(nullable = false, length = 120)
    private String libelle;

    @Column(columnDefinition = "TEXT")
    private String description;

    /** Hiérarchie optionnelle (ex. Biodiversité → Faune). */
    private Long idParent;

    @Builder.Default
    private Integer ordre = 0;

    @Column(nullable = false)
    @Builder.Default
    private Boolean actif = true;

    public enum Axe { CATEGORIE, NATURE }
}