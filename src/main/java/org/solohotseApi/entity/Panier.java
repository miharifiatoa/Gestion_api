package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "panier",
        uniqueConstraints = @UniqueConstraint(name = "uq_panier_id_acteur", columnNames = "id_acteur"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Panier {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idPanier;

    @Column(name = "id_acteur", nullable = false)
    private Long idActeur;

    @Builder.Default
    private LocalDateTime creeLe = LocalDateTime.now();

    private LocalDateTime modifieLe;

    @OneToMany(mappedBy = "panier", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private List<PanierLigne> lignes = new ArrayList<>();
}