package org.solohotseApi.service.impl;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.ActeurDto.RoleDto;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.entity.RoleActeur.Permission;
import org.solohotseApi.repository.RoleActeurRepository;
import org.solohotseApi.service.RoleActeurService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class RoleActeurServiceImpl implements RoleActeurService {

    private final RoleActeurRepository repo;

    /* ═══════════ Lecture ═══════════ */

    @Override
    @Transactional(readOnly = true)
    public List<RoleDto> getAll() {
        return repo.findAllWithScopes().stream().map(RoleActeurServiceImpl::toDto).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public RoleDto getById(Long id) {
        return toDto(find(id));
    }

    @Override
    @Transactional(readOnly = true)
    public RoleDto getByCode(String code) {
        return toDto(repo.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rôle non trouvé")));
    }

    /* ═══════════ Écriture ═══════════ */

    @Override
    public RoleDto create(RoleDto in) {
        if (repo.existsByCodeIgnoreCase(in.code())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Code déjà existant");
        }
        if (repo.existsByDesignationRole(in.designationRole())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Designation déjà existante");
        }

        RoleActeur r = RoleActeur.builder()
                .code(in.code())
                .designationRole(in.designationRole())
                .description(in.description())
                .isSystem(false)                       // jamais fixé par le client
                .niveauHierarchique(in.niveauHierarchique() != null ? in.niveauHierarchique() : 100)
                .accesGlobal(Boolean.TRUE.equals(in.accesGlobal()))
                .includeChildren(in.includeChildren() == null || in.includeChildren())
                .build();
        applyCollections(r, in);
        return toDto(repo.save(r));
    }

    @Override
    public RoleDto update(Long id, RoleDto in) {
        RoleActeur r = findEditable(id);

        if (in.code() != null) r.setCode(in.code());
        if (in.designationRole() != null) r.setDesignationRole(in.designationRole());
        r.setDescription(in.description());
        if (in.niveauHierarchique() != null) r.setNiveauHierarchique(in.niveauHierarchique());
        if (in.accesGlobal() != null) r.setAccesGlobal(in.accesGlobal());
        if (in.includeChildren() != null) r.setIncludeChildren(in.includeChildren());
        applyCollections(r, in);

        return toDto(repo.save(r));
    }

    @Override
    public void delete(Long id) {
        repo.delete(findEditable(id));
    }

    @Override
    public RoleDto setPermissions(Long id, Set<String> permissions) {
        RoleActeur r = findEditable(id);
        replace(r.getPermissions(), toPermissions(permissions));
        return toDto(repo.save(r));
    }

    @Override
    public RoleDto setAcces(Long id, Map<String, Object> body) {
        RoleActeur r = findEditable(id);

        if (body.get("accesGlobal") instanceof Boolean b) r.setAccesGlobal(b);
        if (body.get("includeChildren") instanceof Boolean b) r.setIncludeChildren(b);
        if (body.containsKey("localisationIds")) replace(r.getLocalisationIds(), toLongSet(body.get("localisationIds")));
        if (body.containsKey("programmeIds"))    replace(r.getProgrammeIds(),    toLongSet(body.get("programmeIds")));
        if (body.containsKey("groupementIds"))   replace(r.getGroupementIds(),   toLongSet(body.get("groupementIds")));
        if (body.containsKey("niveauIds"))       replace(r.getNiveauIds(),       toLongSet(body.get("niveauIds")));

        return toDto(repo.save(r));
    }

    /* ═══════════ Helpers ═══════════ */

    private RoleActeur find(Long id) {
        return repo.findByIdWithScopes(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rôle non trouvé"));
    }

    private RoleActeur findEditable(Long id) {
        RoleActeur r = find(id);
        if (Boolean.TRUE.equals(r.getIsSystem())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Rôle système non modifiable");
        }
        return r;
    }

    /** null = champ absent du JSON => on ne touche pas à la collection. */
    private void applyCollections(RoleActeur r, RoleDto in) {
        if (in.permissions() != null)     replace(r.getPermissions(), toPermissions(in.permissions()));
        if (in.localisationIds() != null) replace(r.getLocalisationIds(), in.localisationIds());
        if (in.programmeIds() != null)    replace(r.getProgrammeIds(), in.programmeIds());
        if (in.groupementIds() != null)   replace(r.getGroupementIds(), in.groupementIds());
        if (in.niveauIds() != null)       replace(r.getNiveauIds(), in.niveauIds());
    }

    /** Modifie la collection Hibernate en place (ne jamais la remplacer par une autre instance). */
    private static <T> void replace(Set<T> target, Set<T> source) {
        if (target == source) return;
        target.clear();
        target.addAll(source);
    }

    private static Set<Permission> toPermissions(Set<String> names) {
        try {
            return names.stream()
                    .map(s -> Permission.valueOf(s.trim().toUpperCase()))
                    .collect(Collectors.toCollection(HashSet::new));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Permission inconnue : " + e.getMessage());
        }
    }

    private static Set<Long> toLongSet(Object o) {
        if (!(o instanceof Collection<?> c)) return new HashSet<>();
        try {
            return c.stream()
                    .filter(x -> x instanceof Number || x instanceof String)
                    .map(x -> x instanceof Number n ? n.longValue() : Long.parseLong(((String) x).trim()))
                    .collect(Collectors.toCollection(HashSet::new));
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Identifiant invalide");
        }
    }

    /** Doit être appelé session ouverte : les new HashSet<>(...) initialisent les collections lazy. */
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
                r.isGlobal()
        );
    }
}