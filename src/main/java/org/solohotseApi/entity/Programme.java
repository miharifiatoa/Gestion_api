package org.solohotseApi.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "programme")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Programme {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idProgramme;

    private String nomProgramme;
    private String description;
    private String collaborateur;
    private String dateDebut;
    private String duree;

    @OneToMany(mappedBy = "programme", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    @JsonIgnoreProperties({"programme", "hibernateLazyInitializer", "handler"})
    private List<Activite> activites = new ArrayList<>();
}