package org.solohotseApi.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.*;
import lombok.extern.jackson.Jacksonized;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "localisation")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Jacksonized
public class Localisation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idLocalisation;

    @Column(nullable = false)
    private String nomLocalisation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_niveau", nullable = false)
    @JsonIgnoreProperties({"niveauxEnfants", "localisations", "niveauParent", "hibernateLazyInitializer", "handler"})
    private NiveauLocalisation niveau;

    @OneToMany(mappedBy = "localisation", fetch = FetchType.LAZY)
    @Builder.Default
    @JsonIgnoreProperties({"localisation", "hibernateLazyInitializer", "handler"})
    private List<Groupement> groupements = new ArrayList<>();

    @JsonProperty(value = "idNiveau", access = JsonProperty.Access.READ_ONLY)
    public Long getIdNiveauFlat() {
        return niveau != null ? niveau.getIdNiveau() : null; // adaptez au nom réel du getter
    }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_localisation_parent")
    @JsonIgnoreProperties({"localisationParent", "groupements", "niveau", "hibernateLazyInitializer", "handler"})
    private Localisation localisationParent;

    @JsonProperty(value = "idParent", access = JsonProperty.Access.READ_ONLY)
    public Long getIdParentFlat() {
        return localisationParent != null ? localisationParent.getIdLocalisation() : null;
    }
}