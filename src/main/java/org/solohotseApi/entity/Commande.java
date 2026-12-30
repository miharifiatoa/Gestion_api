package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "commande",
        indexes = {
                @Index(columnList = "acteur"),
                @Index(columnList = "id_acteur, statut"),
                @Index(columnList = "statut, cree_le")
        },
        uniqueConstraints = @UniqueConstraint(columnNames = "reference")
)
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Commande {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idCommande;

    /** Référence lisible : affichée au client, contrôlée à la confirmation. */
    @Column(length = 30)
    private String reference;

    @Column(nullable = false, length = 100)
    private String acteur;

    @Column(nullable = false, length = 25)
    @Builder.Default
    private String statut = CommandeStatut.EN_ATTENTE_PAIEMENT;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @Column(nullable = false, length = 3)
    private String devise;

    @Column(length = 100)
    private String referencePaiement;

    @Builder.Default
    private LocalDateTime creeLe = LocalDateTime.now();

    private LocalDateTime payeLe;

    @Column(name = "id_acteur", nullable = false)
    private Long idActeur;

    @Column(name = "nom_acteur_snapshot", length = 255)
    private String nomActeurSnapshot;

    @OneToMany(mappedBy = "commande", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private List<CommandeLigne> lignes = new ArrayList<>();

    /* ═══════════ Helpers ═══════════ */

    @PrePersist
    void avantInsertion() {
        if (reference == null || reference.isBlank()) {
            reference = Refs.commande();
        }
        if (creeLe == null) {
            creeLe = LocalDateTime.now();
        }
        if (statut == null || statut.isBlank()) {
            statut = CommandeStatut.EN_ATTENTE_PAIEMENT;
        }
    }

    /** Ajoute une ligne et fixe la relation bidirectionnelle. */
    public void addLigne(CommandeLigne ligne) {
        ligne.setCommande(this);
        lignes.add(ligne);
    }

    /** True si la commande peut encore être payée. */
    public boolean estEnAttente() {
        return CommandeStatut.isEnAttente(statut);
    }

    /** True si la commande est payée. */
    public boolean estPayee() {
        return CommandeStatut.isPayee(statut);
    }

    /** True si la commande donne accès aux fichiers originaux. */
    public boolean donneAccesAuxFichiers() {
        return CommandeStatut.donneAcces(statut);
    }
}