package org.solohotseApi.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

@Entity @Table(name = "personne")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class Personne {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idPersonne;

    @Column(nullable = false)
    private String nomComplet;

    @Column(unique = true)
    private String cin;

    @Column(unique = true)
    private String email;
    private String telephone;

    @JsonIgnoreProperties({"personne", "hibernateLazyInitializer", "handler"})
    @OneToOne(mappedBy = "personne", fetch = FetchType.LAZY)
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private Beneficiaire beneficiaire;
}