package org.solohotseApi.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.solohotseApi.dto.*;
import org.solohotseApi.entity.*;
import org.solohotseApi.repository.*;
import org.solohotseApi.service.AccesService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccesServiceImpl implements AccesService {

    private final ActeurRepository acteurRepo;
    private final ActeurAccesRepository accesRepo;
    private final LocalisationRepository localisationRepo;
    private final NiveauLocalisationRepository niveauRepo;
    private final GroupementRepository groupementRepo;
    private final ProgrammeRepository programmeRepo;
    private final ActiviteRepository activiteRepo;
    private final BeneficiaireRepository beneficiaireRepo;

    /* ═══════════ Résolution ═══════════ */

    @Override
    @Transactional(readOnly = true)
    public PerimetreDto resolveEffectif(Long idActeur) {
        Acteur a = acteurRepo.findByIdWithRoleAndPersonne(idActeur)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Acteur introuvable"));
        RoleActeur r = a.getRole();
        if (r == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Acteur sans rôle : " + idActeur);
        }

        if (Boolean.TRUE.equals(r.getAccesGlobal())) {
            return PerimetreDto.globalAll();
        }

        // 1. Périmètre hérité du rôle
        Set<Long> progs = new HashSet<>(safe(r.getProgrammeIds()));
        Set<Long> locs  = new HashSet<>(safe(r.getLocalisationIds()));
        Set<Long> grps  = new HashSet<>(safe(r.getGroupementIds()));
        Set<Long> nivs  = new HashSet<>(safe(r.getNiveauIds()));
        Set<Long> acts  = new HashSet<>();

        // 2. Périmètre propre à l'acteur (ActeurAcces)
        Set<Long> locsInclureEnfants = new HashSet<>();
        Set<Long> locsSansEnfants    = new HashSet<>();
        Set<Long> nivsInclureEnfants = new HashSet<>();

        for (ActeurAcces aa : accesRepo.findByActeurIdActeur(idActeur)) {
            boolean inclure = Boolean.TRUE.equals(aa.getInclureEnfants());
            switch (aa.getTypeAcces()) {
                case PROGRAMME    -> progs.add(aa.getIdCible());
                case GROUPEMENT   -> grps.add(aa.getIdCible());
                case ACTIVITE     -> acts.add(aa.getIdCible());
                case LOCALISATION -> {
                    locs.add(aa.getIdCible());
                    if (inclure) locsInclureEnfants.add(aa.getIdCible());
                    else         locsSansEnfants.add(aa.getIdCible());
                }
                case NIVEAU       -> {
                    nivs.add(aa.getIdCible());
                    if (inclure) nivsInclureEnfants.add(aa.getIdCible());
                }
            }
        }

        // 3. Expansion géographique UNIQUEMENT pour les localisations marquées inclureEnfants
        Set<Long> expandedLocs = new HashSet<>(locs);
        expandedLocs.addAll(expandLocalisationsDescendants(locsInclureEnfants));

        // 4. Si des niveaux avec includeChildren sont donnés, inclure leurs localisations
        //    (uniquement si l'acteur n'a pas déjà des localisations explicites — sinon
        //    on mélange deux sémantiques et on risque d'ouvrir trop large)
        if (!nivsInclureEnfants.isEmpty() && locs.isEmpty()) {
            Set<Long> allNiveaux = new HashSet<>();
            for (Long nid : nivsInclureEnfants) {
                allNiveaux.addAll(niveauRepo.findDescendantNiveauIds(nid));
            }
            if (!allNiveaux.isEmpty()) {
                expandedLocs.addAll(localisationRepo.findIdsByNiveauIds(allNiveaux));
            }
        }

        // 5. Expansion groupements / activités
        Set<Long> expandedGrps = new HashSet<>(grps);
        if (!expandedLocs.isEmpty()) {
            expandedGrps.addAll(groupementRepo.findIdsByLocalisations(expandedLocs));
        }

        Set<Long> expandedActs = new HashSet<>(acts);
        if (!progs.isEmpty()) {
            expandedActs.addAll(activiteRepo.findIdsByProgrammeIds(progs));
        }

        return new PerimetreDto(
                false,
                List.copyOf(progs),
                List.copyOf(expandedLocs),
                List.copyOf(expandedGrps),
                List.copyOf(nivs),
                List.copyOf(expandedActs)
        );
    }

    /* ═══════════ EXPANSION GÉOGRAPHIQUE CORRIGÉE ═══════════ */

    /**
     * Descend l'arbre des localisations via localisationParent.
     * Ne filtre PAS par niveau : une commune d'un autre district n'est JAMAIS incluse,
     * contrairement à l'ancienne version qui utilisait findIdsByNiveauIds().
     */
    private Set<Long> expandLocalisationsDescendants(Set<Long> rootIds) {
        Set<Long> out = new HashSet<>();
        if (rootIds == null || rootIds.isEmpty()) return out;

        Deque<Long> frontier = new ArrayDeque<>(rootIds);
        Set<Long> visited = new HashSet<>(rootIds);

        while (!frontier.isEmpty()) {
            Long current = frontier.poll();
            for (Long child : localisationRepo.findChildIdsOf(current)) {
                if (visited.add(child)) {
                    out.add(child);
                    frontier.add(child);
                }
            }
        }
        return out;
    }

    /* ═══════════ Lecture ═══════════ */

    @Override
    @Transactional(readOnly = true)
    public List<AccesEntryDto> listActeurAcces(Long idActeur) {
        return accesRepo.findByActeurIdActeur(idActeur).stream()
                .map(this::toDto).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<AccesEntryDto> listRoleAcces(Long idActeur) {
        Acteur a = acteurRepo.findByIdWithRoleAndPersonne(idActeur)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Acteur introuvable"));
        RoleActeur r = a.getRole();
        if (r == null) return List.of();

        boolean inclure = Boolean.TRUE.equals(r.getIncludeChildren());

        Stream<AccesEntryDto> progs = safe(r.getProgrammeIds()).stream()
                .map(id -> new AccesEntryDto(null, ActeurAcces.TypeAcces.PROGRAMME, id,
                        inclure, libelle("PROGRAMME", id), "ROLE"));

        Stream<AccesEntryDto> locs = safe(r.getLocalisationIds()).stream()
                .map(id -> new AccesEntryDto(null, ActeurAcces.TypeAcces.LOCALISATION, id,
                        inclure, libelle("LOCALISATION", id), "ROLE"));

        Stream<AccesEntryDto> grps = safe(r.getGroupementIds()).stream()
                .map(id -> new AccesEntryDto(null, ActeurAcces.TypeAcces.GROUPEMENT, id,
                        false, libelle("GROUPEMENT", id), "ROLE"));

        Stream<AccesEntryDto> nivs = safe(r.getNiveauIds()).stream()
                .map(id -> new AccesEntryDto(null, ActeurAcces.TypeAcces.NIVEAU, id,
                        inclure, libelle("NIVEAU", id), "ROLE"));

        return Stream.of(progs, locs, grps, nivs)
                .flatMap(s -> s)
                .collect(Collectors.toList());
    }

    private AccesEntryDto toDto(ActeurAcces aa) {
        return new AccesEntryDto(
                aa.getIdAcces(), aa.getTypeAcces(), aa.getIdCible(),
                aa.getInclureEnfants(),
                libelle(aa.getTypeAcces().name(), aa.getIdCible()), "ACTEUR");
    }

    private String libelle(String type, Long id) {
        try {
            return switch (type) {
                case "PROGRAMME"    -> programmeRepo.findById(id).map(Programme::getNomProgramme).orElse("#" + id);
                case "LOCALISATION" -> localisationRepo.findById(id).map(Localisation::getNomLocalisation).orElse("#" + id);
                case "GROUPEMENT"   -> groupementRepo.findById(id).map(Groupement::getNomGroupement).orElse("#" + id);
                case "NIVEAU"       -> "#" + id;
                case "ACTIVITE"     -> activiteRepo.findById(id).map(Activite::getNomActivite).orElse("#" + id);
                default -> "#" + id;
            };
        } catch (Exception e) {
            return "#" + id;
        }
    }

    /* ═══════════ Écriture ═══════════ */

    @Override
    @Transactional
    public void replaceActeurAcces(Long idActeur, List<AccesWriteRequest> entries, Long accordePar) {
        Acteur a = acteurRepo.findById(idActeur)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Acteur introuvable"));
        accesRepo.deleteByActeurId(idActeur);
        if (entries != null) {
            for (AccesWriteRequest req : entries) {
                ActeurAcces aa = ActeurAcces.builder()
                        .acteur(a).typeAcces(req.typeAcces()).idCible(req.idCible())
                        .inclureEnfants(req.inclureEnfants() == null ? Boolean.TRUE : req.inclureEnfants())
                        .accordePar(accordePar).build();
                accesRepo.save(aa);
            }
        }
    }

    @Override
    @Transactional
    public AccesEntryDto addActeurAcces(Long idActeur, AccesWriteRequest req, Long accordePar) {
        Acteur a = acteurRepo.findById(idActeur)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Acteur introuvable"));
        ActeurAcces aa = accesRepo.findByActeurIdActeurAndTypeAccesAndIdCible(
                        idActeur, req.typeAcces(), req.idCible())
                .orElseGet(() -> accesRepo.save(ActeurAcces.builder()
                        .acteur(a).typeAcces(req.typeAcces()).idCible(req.idCible())
                        .inclureEnfants(req.inclureEnfants() == null ? Boolean.TRUE : req.inclureEnfants())
                        .accordePar(accordePar).build()));
        return toDto(aa);
    }

    @Override
    @Transactional
    public void removeActeurAcces(Long idActeur, ActeurAcces.TypeAcces type, Long idCible) {
        accesRepo.findByActeurIdActeurAndTypeAccesAndIdCible(idActeur, type, idCible)
                .ifPresent(accesRepo::delete);
    }

    /* ═══════════ Helpers de garde (performants) ═══════════ */

    @Override
    @Transactional(readOnly = true)
    public boolean canAccessProgramme(Long idActeur, Long idProg) {
        Acteur a = acteurRepo.findByIdWithRoleAndPersonne(idActeur).orElse(null);
        if (a == null) return false;
        RoleActeur r = a.getRole();
        if (r != null && Boolean.TRUE.equals(r.getAccesGlobal())) return true;
        if (r != null && safe(r.getProgrammeIds()).contains(idProg)) return true;

        // Accès direct acteur → programme
        if (accesRepo.existsByActeurAndCible(idActeur, ActeurAcces.TypeAcces.PROGRAMME, idProg)) return true;

        // Fallback : accès via une activité du programme
        return activiteRepo.existsActeurAccesOnActiviteOfProgramme(idActeur, idProg);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canAccessActivite(Long idActeur, Long idAct) {
        Acteur a = acteurRepo.findByIdWithRoleAndPersonne(idActeur).orElse(null);
        if (a == null) return false;
        RoleActeur r = a.getRole();
        if (r != null && Boolean.TRUE.equals(r.getAccesGlobal())) return true;

        if (accesRepo.existsByActeurAndCible(idActeur, ActeurAcces.TypeAcces.ACTIVITE, idAct)) return true;

        // Fallback : accès via le programme de l'activité
        return activiteRepo.findById(idAct)
                .map(ac -> ac.getProgramme() != null
                        && canAccessProgramme(idActeur, ac.getProgramme().getIdProgramme()))
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canAccessGroupement(Long idActeur, Long idGrp) {
        Acteur a = acteurRepo.findByIdWithRoleAndPersonne(idActeur).orElse(null);
        if (a == null) return false;
        RoleActeur r = a.getRole();
        if (r != null && Boolean.TRUE.equals(r.getAccesGlobal())) return true;
        if (r != null && safe(r.getGroupementIds()).contains(idGrp)) return true;

        if (accesRepo.existsByActeurAndCible(idActeur, ActeurAcces.TypeAcces.GROUPEMENT, idGrp)) return true;

        // Fallback : via localisation du groupement
        return groupementRepo.findById(idGrp)
                .map(g -> g.getLocalisation() != null
                        && canAccessLocalisation(idActeur, g.getLocalisation().getIdLocalisation()))
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canAccessLocalisation(Long idActeur, Long idLoc) {
        Acteur a = acteurRepo.findByIdWithRoleAndPersonne(idActeur).orElse(null);
        if (a == null) return false;
        RoleActeur r = a.getRole();
        if (r != null && Boolean.TRUE.equals(r.getAccesGlobal())) return true;
        if (r != null && safe(r.getLocalisationIds()).contains(idLoc)) return true;

        if (accesRepo.existsByActeurAndCible(idActeur, ActeurAcces.TypeAcces.LOCALISATION, idLoc)) return true;

        // Fallback : remonter l'arbre — l'acteur a-t-il accès à un ancêtre avec inclureEnfants ?
        List<Long> ancetres = findAncetres(idLoc);
        if (ancetres.isEmpty()) return false;
        return accesRepo.findByActeurIdActeurAndTypeAcces(idActeur, ActeurAcces.TypeAcces.LOCALISATION)
                .stream()
                .filter(aa -> Boolean.TRUE.equals(aa.getInclureEnfants()))
                .anyMatch(aa -> ancetres.contains(aa.getIdCible()));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canAccessBeneficiaire(Long idActeur, Long idBenef) {
        return beneficiaireRepo.findById(idBenef)
                .map(b -> b.getGroupement() != null
                        && canAccessGroupement(idActeur, b.getGroupement().getIdGroupement()))
                .orElse(false);
    }

    /* ═══════════ Helpers privés ═══════════ */

    private List<Long> findAncetres(Long idLoc) {
        List<Long> out = new ArrayList<>();
        Long current = idLoc;
        Set<Long> visited = new HashSet<>();
        while (current != null && visited.add(current)) {
            Optional<Localisation> l = localisationRepo.findByIdWithNiveau(current);
            if (l.isEmpty()) break;
            Localisation loc = l.get();
            Localisation parent = loc.getLocalisationParent();
            if (parent == null) break;
            current = parent.getIdLocalisation();
            out.add(current);
        }
        return out;
    }

    private static <T> Set<T> safe(Set<T> s) {
        return s == null ? Collections.emptySet() : s;
    }

    /* ═══════════ Visibilité croisée ═══════════ */

    @Override
    @Transactional(readOnly = true)
    public boolean isGlobal(Long idActeur) {
        if (idActeur == null) return false;
        return acteurRepo.findByIdWithRoleAndPersonne(idActeur)
                .map(a -> a.getRole() != null && Boolean.TRUE.equals(a.getRole().getAccesGlobal()))
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean samePerimetre(Long me, Long other) {
        if (me == null || other == null) return false;
        if (me.equals(other)) return true;

        PerimetreDto pMe    = resolveEffectif(me);
        PerimetreDto pOther = resolveEffectif(other);

        if (pMe.global() || pOther.global()) return true;

        return intersect(pMe.programmes(),   pOther.programmes())
                || intersect(pMe.localisations(), pOther.localisations())
                || intersect(pMe.groupements(),   pOther.groupements())
                || intersect(pMe.activites(),     pOther.activites());
    }

    private static boolean intersect(List<Long> a, List<Long> b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) return false;
        Set<Long> small = new HashSet<>(a.size() <= b.size() ? a : b);
        List<Long> large = a.size() <= b.size() ? b : a;
        for (Long id : large) if (small.contains(id)) return true;
        return false;
    }
}