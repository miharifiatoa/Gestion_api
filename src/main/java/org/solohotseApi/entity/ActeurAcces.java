package org.solohotseApi.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "acteur_acces")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@JsonIgnoreProperties({"hibernateLazyInitializer","handler"})
public class ActeurAcces {

    public enum TypeAcces { PROGRAMME, LOCALISATION, GROUPEMENT, NIVEAU, ACTIVITE }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idAcces;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_acteur", nullable = false)
    @JsonIgnore
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private Acteur acteur;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_acces", nullable = false, length = 20)
    private TypeAcces typeAcces;

    @Column(name = "id_cible", nullable = false)
    private Long idCible;

    @Column(name = "inclure_enfants", nullable = false)
    @Builder.Default
    private Boolean inclureEnfants = true;

    @Column(name = "accorde_le", nullable = false)
    @Builder.Default
    private LocalDateTime accordeLe = LocalDateTime.now();

    @Column(name = "accorde_par")
    private Long accordePar;
}