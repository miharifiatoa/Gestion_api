package org.solohotseApi.dto;

import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.Personne;
import org.solohotseApi.entity.RoleActeur;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

public record ActeurDto(
        Long idActeur,
        String nomUtilisateur,
        Boolean actif,
        PersonneDto personne,
        RoleDto role,
        Set<Long> localisationIds,      // ← NOUVEAU : périmètre propre (ActeurAcces)
        Set<Long> programmeIds,         // ← NOUVEAU
        Set<Long> groupementIds         // ← NOUVEAU
) {
    public record PersonneDto(Long idPersonne, String nomComplet, String email,
                              String telephone, String cin) {
        /** F-12 : CIN/téléphone masqués pour le staff non global. */
        public PersonneDto masquee() {
            return new PersonneDto(idPersonne, nomComplet, email,
                    org.solohotseApi.dto.PersonneDto.masquer(telephone),
                    org.solohotseApi.dto.PersonneDto.masquer(cin));
        }
    }

    public record RoleDto(
            Long idRoleActeur, String code, String designationRole, String description,
            Boolean isSystem, Integer niveauHierarchique, Boolean accesGlobal, Boolean includeChildren,
            Set<String> permissions, Set<Long> localisationIds, Set<Long> niveauIds,
            Set<Long> programmeIds, Set<Long> groupementIds, boolean global) {}

    public static RoleDto toDto(RoleActeur r) {
        if (r == null) return null;
        return new RoleDto(
                r.getIdRoleActeur(), r.getCode(), r.getDesignationRole(), r.getDescription(),
                r.getIsSystem(), r.getNiveauHierarchique(), r.getAccesGlobal(), r.getIncludeChildren(),
                r.getPermissions().stream().map(Enum::name).collect(Collectors.toCollection(HashSet::new)),
                new HashSet<>(r.getLocalisationIds()),
                new HashSet<>(r.getNiveauIds()),
                new HashSet<>(r.getProgrammeIds()),
                new HashSet<>(r.getGroupementIds()),
                r.isGlobal());
    }

    /** Version courte : sans périmètre propre (utilisée par login, create, etc.). */
    public static ActeurDto from(Acteur a) {
        return from(a, Set.of(), Set.of(), Set.of());
    }

    /** Version complète : avec périmètre propre à l'acteur. */
    public static ActeurDto from(Acteur a,
                                 Set<Long> localisationIds,
                                 Set<Long> programmeIds,
                                 Set<Long> groupementIds) {
        if (a == null) return null;
        Personne p = a.getPersonne();
        return new ActeurDto(
                a.getIdActeur(), a.getNomUtilisateur(), a.getActif(),
                p == null ? null : new PersonneDto(
                        p.getIdPersonne(), p.getNomComplet(), p.getEmail(), p.getTelephone(), p.getCin()),
                toDto(a.getRole()),
                localisationIds == null ? Set.of() : localisationIds,
                programmeIds    == null ? Set.of() : programmeIds,
                groupementIds   == null ? Set.of() : groupementIds);
    }
}