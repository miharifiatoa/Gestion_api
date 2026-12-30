package org.solohotseApi.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "valeur_attribut", indexes = {
        @Index(columnList = "id_attribut"),
        @Index(columnList = "id_beneficiaire")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class ValeurAttribut {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long idValeur;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String valeur;

    @Column(columnDefinition = "TEXT", nullable = true)
    @Builder.Default
    private String description = "partiel";

    @Builder.Default
    private LocalDateTime dateSaisie = LocalDateTime.now();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_attribut")
    @JsonIgnoreProperties({"valeurs", "hibernateLazyInitializer", "handler"})
    private AttributDefinition attribut;

    // 0..1 : une valeur peut ne concerner aucun bénéficiaire
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_beneficiaire")
    @JsonIgnoreProperties({"valeurs", "groupement", "hibernateLazyInitializer", "handler"})
    private Beneficiaire beneficiaire;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_groupement")
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private Groupement groupement;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_localisation")
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private Localisation localisation;

    @JsonProperty(value = "idGroupement", access = JsonProperty.Access.READ_ONLY)
    public Long getIdGroupementFlat() { return groupement != null ? groupement.getIdGroupement() : null; }

    @JsonProperty(value = "idLocalisation", access = JsonProperty.Access.READ_ONLY)
    public Long getIdLocalisationFlat() { return localisation != null ? localisation.getIdLocalisation() : null; }
}