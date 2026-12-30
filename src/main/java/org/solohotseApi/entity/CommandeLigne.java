package org.solohotseApi.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "commande_ligne", indexes = @Index(columnList = "idMedia"))
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CommandeLigne {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idLigne;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_commande")
    @JsonIgnore
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private Commande commande;

    @Column(nullable = false)
    private Long idMedia;

    /** Titre du média au moment de la commande (figé). */
    @Column(name = "titre_snapshot", length = 255)
    private String titreSnapshot;

    @Column(nullable = false, length = 20)
    private String licence;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal prixApplique;

    @Column(nullable = false, length = 3)
    private String devise;
}