package org.solohotseApi.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotEmpty;
import lombok.*;
import java.util.*;

@Entity
@Table(name = "activite")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor @Builder
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class Activite {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idActivite;

    private String nomActivite;
    private String typeActivite;
    private String objectifActivite;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_programme", nullable = false)
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private Programme programme;

    @OneToMany(mappedBy = "activite", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    @ToString.Exclude @EqualsAndHashCode.Exclude
    @JsonIgnoreProperties({"activite", "hibernateLazyInitializer", "handler"})
    private List<AttributDefinition> attributDefinitions = new ArrayList<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "activite_groupement",
            joinColumns = @JoinColumn(name = "id_activite"),
            inverseJoinColumns = @JoinColumn(name = "id_groupement")
    )
    @Builder.Default
    @ToString.Exclude @EqualsAndHashCode.Exclude
    @NotEmpty(message = "Une activité doit avoir au moins un groupement")
    private Set<Groupement> groupements = new HashSet<>();

    @JsonProperty(value = "idProgramme", access = JsonProperty.Access.READ_ONLY)
    public Long getIdProgrammeFlat() {
        return programme != null ? programme.getIdProgramme() : null;
    }
}