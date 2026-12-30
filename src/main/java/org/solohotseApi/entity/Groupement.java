package org.solohotseApi.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "groupement")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor @Builder
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"}) // fixe le 500 à la racine
public class Groupement {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idGroupement;

    @Column(nullable = false)
    private String nomGroupement;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_localisation", nullable = false)
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private Localisation localisation;

    @OneToMany(mappedBy = "groupement", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    @ToString.Exclude @EqualsAndHashCode.Exclude
    @JsonIgnore // jamais renvoyé en GET /groupements sinon N+1
    private List<Beneficiaire> beneficiaires = new ArrayList<>();

    // --- RELATION INVERSE VERS ACTIVITE ---
    @ManyToMany(mappedBy = "groupements", fetch = FetchType.LAZY)
    @Builder.Default
    @ToString.Exclude @EqualsAndHashCode.Exclude
    @JsonIgnore
    private Set<Activite> activites = new HashSet<>();

    // Groupement.java
    @JsonProperty(value = "idLocalisation", access = JsonProperty.Access.READ_ONLY)
    public Long getIdLocalisationFlat() {
        return localisation != null ? localisation.getIdLocalisation() : null;
    }
}