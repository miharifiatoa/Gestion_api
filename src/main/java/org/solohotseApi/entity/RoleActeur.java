package org.solohotseApi.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import lombok.extern.jackson.Jacksonized;
import java.util.*;

@Entity
@Table(name = "role_acteur")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder @Jacksonized
public class RoleActeur {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idRoleActeur;

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Column(nullable = false, unique = true)
    private String designationRole;

    private String description;

    @Column(nullable = false)
    @Builder.Default
    private Boolean isSystem = false;

    @Column(nullable = false)
    @Builder.Default
    private Integer niveauHierarchique = 100;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "role_permissions",
            joinColumns = @JoinColumn(name = "id_role_acteur"),
            uniqueConstraints = @UniqueConstraint(
                    name = "uk_role_permissions",
                    columnNames = {"id_role_acteur", "permission"}))
    @Enumerated(EnumType.STRING)
    @Column(name = "permission", nullable = false, length = 50)
    @Builder.Default
    private Set<Permission> permissions = new HashSet<>();

    @Column(nullable = false)
    @Builder.Default
    private Boolean accesGlobal = false;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "role_localisations", joinColumns = @JoinColumn(name = "id_role_acteur"))
    @Column(name = "id_localisation")
    @Builder.Default
    private Set<Long> localisationIds = new HashSet<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "role_niveaux", joinColumns = @JoinColumn(name = "id_role_acteur"))
    @Column(name = "id_niveau")
    @Builder.Default
    private Set<Long> niveauIds = new HashSet<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "role_programmes", joinColumns = @JoinColumn(name = "id_role_acteur"))
    @Column(name = "id_programme")
    @Builder.Default
    private Set<Long> programmeIds = new HashSet<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "role_groupements", joinColumns = @JoinColumn(name = "id_role_acteur"))
    @Column(name = "id_groupement")
    @Builder.Default
    private Set<Long> groupementIds = new HashSet<>();

    @Column(nullable = false)
    @Builder.Default
    private Boolean includeChildren = true;

    @OneToMany(mappedBy = "role", fetch = FetchType.LAZY)
    @JsonIgnore
    @ToString.Exclude @EqualsAndHashCode.Exclude
    @Builder.Default
    private List<Acteur> acteurs = new ArrayList<>();

    /* ═══════════════════════════ Helpers ═══════════════════════════ */

    public boolean hasPermission(Permission p) {
        return accesGlobal || permissions.contains(Permission.ALL) || permissions.contains(p);
    }

    /**
     * Un client n'est JAMAIS global, même si tous les scopes sont vides.
     * Sinon, un client sans localisation/programme verrait tout le terrain.
     */
    public boolean isGlobal() {
        if ("CLIENT".equalsIgnoreCase(code)) return false;
        return Boolean.TRUE.equals(accesGlobal);
    }

    public enum Permission {
        ALL,
        PROGRAMME_READ, PROGRAMME_WRITE, ACTIVITE_READ, ACTIVITE_WRITE,
        BENEFICIAIRE_READ, BENEFICIAIRE_WRITE,
        GROUPEMENT_READ, GROUPEMENT_WRITE,
        LOCALISATION_READ, LOCALISATION_WRITE,
        VALEUR_READ, VALEUR_WRITE, ATTRIBUT_READ, ATTRIBUT_WRITE,
        IMPORT_EXCEL, EXPORT_CSV, ANALYTICS_READ,
        MEDIA_READ, MEDIA_WRITE, LICENCE_READ, LICENCE_WRITE,
        TARIF_READ, TARIF_WRITE, COMMANDE_READ, COMMANDE_WRITE, PAIEMENT_WRITE,
        AUDIT_READ, ACTEUR_READ, ACTEUR_WRITE, ROLE_WRITE,
        NOTIFICATION_READ, NOTIFICATION_WRITE
    }
}