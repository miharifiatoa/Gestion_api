package org.solohotseApi.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "niveau_localisation")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder // enlève @Jacksonized, garde Builder si tu y tiens vraiment
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"}) // <- INDISPENSABLE au niveau classe
public class NiveauLocalisation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idNiveau;

    @Column(nullable = false)
    private String nomNiveau;

    @Column(nullable = false)
    private Integer ordre;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_niveau_parent")
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private NiveauLocalisation niveauParent;

    @OneToMany(mappedBy = "niveauParent", fetch = FetchType.LAZY)
    @Builder.Default
    @ToString.Exclude @EqualsAndHashCode.Exclude
    @JsonIgnore // <- on ne renvoie jamais les enfants dans un GET all, sinon boucle infinie + N+1
    private List<NiveauLocalisation> niveauxEnfants = new ArrayList<>();

    @OneToMany(mappedBy = "niveau", fetch = FetchType.LAZY)
    @Builder.Default
    @ToString.Exclude @EqualsAndHashCode.Exclude
    @JsonIgnore // <- pareil
    private List<Localisation> localisations = new ArrayList<>();

    // Pour quand même avoir l'id du parent dans le JSON sans charger tout l'objet
    public Long getIdNiveauParent() {
        return niveauParent != null ? niveauParent.getIdNiveau() : null;
    }
}