package org.solohotseApi.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.*;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "beneficiaire")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor @Builder
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class Beneficiaire {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idBeneficiaire;

    @Column(nullable = false, unique = true)
    private String codeIdentificationBeneficiaire;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_groupement", nullable = false)
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private Groupement groupement;

    @JsonIgnoreProperties({"beneficiaire", "hibernateLazyInitializer", "handler"})
    @OneToOne(fetch = FetchType.LAZY, optional = false, cascade = CascadeType.ALL)
    @JoinColumn(name = "id_personne", nullable = false, unique = true)
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private Personne personne;

    @OneToMany(mappedBy = "beneficiaire", cascade = CascadeType.REMOVE, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    @JsonIgnore
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private List<ValeurAttribut> valeurs = new ArrayList<>();

    @JsonProperty(value = "idGroupement", access = JsonProperty.Access.READ_ONLY)
    public Long getIdGroupementFlat() {
        return groupement != null ? groupement.getIdGroupement() : null;
    }
}