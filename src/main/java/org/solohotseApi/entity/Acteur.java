package org.solohotseApi.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.*;
import lombok.extern.jackson.Jacksonized;

@Entity @Table(name = "acteur")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder @Jacksonized
public class Acteur {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idActeur;

    @Column(nullable = false, unique = true)
    private String nomUtilisateur;

    @Column(nullable = false)
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String motDePasse;

    @Column(nullable = false)
    @Builder.Default
    private Boolean actif = true;

    /** F-07 : incrémenté à chaque changement de mot de passe → les anciens JWT (claim tv) sont refusés. */
    @Builder.Default
    private Integer tokenVersion = 0;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "id_role_acteur")
    @JsonIgnoreProperties({"acteurs", "hibernateLazyInitializer", "handler",
            "global", "localisationIds", "niveauIds", "programmeIds", "groupementIds"})
    private RoleActeur role;

    @OneToOne(cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    @JoinColumn(name = "id_personne")
    @JsonIgnoreProperties({"hibernateLazyInitializer"})
    private Personne personne;

    @Transient
    @JsonProperty("idRoleActeur")
    private Long idRoleActeur;

    public Long getIdRoleActeur() { return idRoleActeur; }
    public void setIdRoleActeur(Long idRoleActeur) { this.idRoleActeur = idRoleActeur; }

    @OneToMany(mappedBy = "acteur", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    @JsonIgnore
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private java.util.List<ActeurAcces> acces = new java.util.ArrayList<>();

}