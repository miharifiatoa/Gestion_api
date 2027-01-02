package org.solohotseApi.service.impl;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.ActeurDto;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.ActeurAcces;
import org.solohotseApi.entity.Personne;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.ActeurAccesRepository;
import org.solohotseApi.repository.ActeurRepository;
import org.solohotseApi.repository.BeneficiaireRepository;
import org.solohotseApi.repository.PersonneRepository;
import org.solohotseApi.repository.RoleActeurRepository;
import org.solohotseApi.service.AccesService;
import org.solohotseApi.service.ActeurService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class ActeurServiceImpl implements ActeurService {

    private final ActeurRepository acteurRepository;
    private final RoleActeurRepository roleActeurRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccesService accesService;
    private final ActeurAccesRepository acteurAccesRepository;
    private final BeneficiaireRepository beneficiaireRepository;
    private final PersonneRepository personneRepository;

    /** Code du rôle d'administration système (voir FirstAdminService). */
    private static final String ADMIN_SYS_CODE = "ADMIN_SYS";

    /* ═══════════ Entités (usage interne) ═══════════ */

    @Override
    @Transactional(readOnly = true)
    public List<Acteur> getAll() {
        return acteurRepository.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public Acteur getById(Long id) {
        return acteurRepository.findByIdWithRoleAndPersonne(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Acteur non trouvé id: " + id));
    }

    @Override
    public Acteur create(Acteur entity) {
        if (acteurRepository.existsByNomUtilisateur(entity.getNomUtilisateur())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Nom d'utilisateur déjà pris");
        }
        if (entity.getMotDePasse() == null || entity.getMotDePasse().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mot de passe obligatoire");
        }

        Long idRole = resolveRoleId(entity);
        if (idRole == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le rôle (idRoleActeur) est obligatoire.");
        }
        entity.setRole(findRole(idRole));
        entity.setIdActeur(null);
        entity.setMotDePasse(passwordEncoder.encode(entity.getMotDePasse()));
        return acteurRepository.save(entity);
    }

    @Override
    public Acteur update(Long id, Acteur entity) {
        Acteur existing = getById(id);

        if (entity.getNomUtilisateur() != null) existing.setNomUtilisateur(entity.getNomUtilisateur());
        if (entity.getActif() != null) existing.setActif(entity.getActif());

        Long idRole = resolveRoleId(entity);
        if (idRole != null) existing.setRole(findRole(idRole));   // sinon : rôle inchangé

        if (entity.getPersonne() != null) {
            if (existing.getPersonne() == null) {
                existing.setPersonne(entity.getPersonne());
            } else {
                var src = entity.getPersonne();
                var dst = existing.getPersonne();
                dst.setNomComplet(src.getNomComplet());
                dst.setEmail(src.getEmail());
                dst.setTelephone(src.getTelephone());
                dst.setCin(src.getCin());
            }
        }

        if (entity.getMotDePasse() != null && !entity.getMotDePasse().isBlank()) {
            existing.setMotDePasse(passwordEncoder.encode(entity.getMotDePasse()));
            // F-07 : révoque les JWT émis avant ce changement de mot de passe
            existing.setTokenVersion((existing.getTokenVersion() == null ? 0 : existing.getTokenVersion()) + 1);
        }
        return acteurRepository.save(existing);
    }

    @Override
    public void delete(Long id) {
        Acteur a = acteurRepository.findById(id)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Acteur introuvable"));

        // 1) Dernier admin-sys : jamais supprimable (on perdrait toute administration).
        boolean admin = a.getRole() != null && ADMIN_SYS_CODE.equalsIgnoreCase(a.getRole().getCode());
        if (admin && acteurRepository.countByRole_CodeIgnoreCaseAndIdActeurNot(ADMIN_SYS_CODE, id) == 0) {
            throw new IllegalStateException(
                    "Impossible de supprimer le dernier admin-sys : créez d'abord un autre admin-sys");
        }

        // 2) Personne partagée : Acteur.personne est en cascade ALL — supprimer
        //    l'acteur supprimerait la personne, donc casserait un bénéficiaire de
        //    terrain (FK id_personne) ou un autre acteur qui la partage. On
        //    détache la personne de l'acteur, on ne la supprime que si personne
        //    d'autre ne l'utilise.
        Personne pers = a.getPersonne();
        a.setPersonne(null);
        boolean partagee = pers != null && pers.getIdPersonne() != null
                && (beneficiaireRepository.findByPersonne_IdPersonne(pers.getIdPersonne()).isPresent()
                    || acteurRepository.existsByPersonne_IdPersonneAndIdActeurNot(pers.getIdPersonne(), id));
        if (pers != null && pers.getIdPersonne() != null && !partagee) {
            personneRepository.delete(pers);   // personne propre à cet acteur
        }

        acteurRepository.delete(a);
    }

    @Override
    @Transactional
    public ActeurDto definirActif(Long id, boolean actif) {
        Acteur a = acteurRepository.findById(id)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Acteur introuvable"));
        if (!actif) {
            // même garde que la suppression : jamais de dernier admin-sys inactif
            boolean admin = a.getRole() != null && ADMIN_SYS_CODE.equalsIgnoreCase(a.getRole().getCode());
            if (admin && acteurRepository.countByRole_CodeIgnoreCaseAndIdActeurNot(ADMIN_SYS_CODE, id) == 0) {
                throw new IllegalStateException(
                        "Impossible de désactiver le dernier admin-sys : créez d'abord un autre admin-sys");
            }
        }
        a.setActif(actif);
        return ActeurDto.from(acteurRepository.save(a));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Acteur> listerActeurParSonRole(Long idRole) {
        return acteurRepository.findByRoleId(idRole);
    }

    /* ═══════════ DTO (API HTTP) ═══════════ */

    @Override
    public ActeurDto createDto(Acteur entity) {
        return ActeurDto.from(create(entity));
    }

    @Override
    public ActeurDto updateDto(Long id, Acteur entity) {
        return ActeurDto.from(update(id, entity));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActeurDto> listerParRoleDto(Long idRole, Long me) {
        return acteurRepository.findByRoleId(idRole).stream()
                .filter(a -> me == null || isGlobal(me)
                        || a.getIdActeur().equals(me)
                        || accesService.samePerimetre(me, a.getIdActeur()))
                .map(ActeurDto::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isGlobal(Long idActeur) {
        if (idActeur == null) return false;
        return acteurRepository.findByIdWithRoleAndPersonne(idActeur)
                .map(a -> a.getRole() != null && Boolean.TRUE.equals(a.getRole().getAccesGlobal()))
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActeurDto> getAllWithScopes(Long me) {
        List<Acteur> all = acteurRepository.findAll();
        return all.stream()
                .filter(a -> me == null || isGlobal(me)
                        || a.getIdActeur().equals(me)
                        || accesService.samePerimetre(me, a.getIdActeur()))
                .map(this::toDtoWithPerimetre)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ActeurDto getByIdWithScopes(Long id) {
        return toDtoWithPerimetre(getById(id));
    }

    private ActeurDto toDtoWithPerimetre(Acteur a) {
        var acces = acteurAccesRepository.findByActeurIdActeur(a.getIdActeur());
        Set<Long> locs = acces.stream()
                .filter(x -> x.getTypeAcces() == ActeurAcces.TypeAcces.LOCALISATION)
                .map(ActeurAcces::getIdCible).collect(Collectors.toSet());
        Set<Long> progs = acces.stream()
                .filter(x -> x.getTypeAcces() == ActeurAcces.TypeAcces.PROGRAMME)
                .map(ActeurAcces::getIdCible).collect(Collectors.toSet());
        Set<Long> grps = acces.stream()
                .filter(x -> x.getTypeAcces() == ActeurAcces.TypeAcces.GROUPEMENT)
                .map(ActeurAcces::getIdCible).collect(Collectors.toSet());
        return ActeurDto.from(a, locs, progs, grps);
    }


    /* ═══════════ Helpers ═══════════ */

    /** Accepte {"role":{"idRoleActeur":1}} ou {"idRoleActeur":1}. */
    private static Long resolveRoleId(Acteur a) {
        if (a.getRole() != null && a.getRole().getIdRoleActeur() != null) {
            return a.getRole().getIdRoleActeur();
        }
        return a.getIdRoleActeur();
    }

    private RoleActeur findRole(Long idRole) {
        return roleActeurRepository.findById(idRole)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rôle introuvable : " + idRole));
    }
}