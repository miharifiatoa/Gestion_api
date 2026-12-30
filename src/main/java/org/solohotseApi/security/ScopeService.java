package org.solohotseApi.security;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.*;
import org.solohotseApi.repository.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.context.annotation.RequestScope;

import java.util.*;
import java.util.function.Function;

@Service
@RequestScope // calculé une seule fois par requête HTTP
@RequiredArgsConstructor
public class ScopeService {

    private final ActeurAccesProvider acces;
    private final ActiviteRepository activiteRepo;
    private final AttributDefinitionRepository attributRepo;
    private final LocalisationRepository localisationRepo;
    private final NiveauLocalisationRepository niveauRepo;
    private final GroupementRepository groupementRepo;
    private final BeneficiaireRepository beneficiaireRepo;

    private Scope cached;

    public Scope get() {
        if (cached == null) cached = compute();
        return cached;
    }

    /* ═════════ Calcul du périmètre ═════════ */
    private Scope compute() {
        var a = acces.load();
        if (a.global()) return Scope.all();

        Set<Long> prog = new HashSet<>(), act = new HashSet<>(), loc = new HashSet<>(),
                grp = new HashSet<>(), niv = new HashSet<>(), locKids = new HashSet<>();

        for (var e : a.entries()) {
            Long id = e.idCible();
            switch (e.type()) {
                case "PROGRAMME"    -> prog.add(id);
                case "ACTIVITE"     -> act.add(id);
                case "GROUPEMENT"   -> grp.add(id);
                case "LOCALISATION" -> { loc.add(id); if (e.inclureEnfants()) locKids.add(id); }
                case "NIVEAU"       -> { niv.add(id); if (e.inclureEnfants()) niv.addAll(niveauRepo.findDescendantNiveauIds(id)); }
                default -> { }
            }
        }

        Map<Long, Long> parentOf = new HashMap<>();
        Map<Long, List<Long>> kids = new HashMap<>();
        for (Object[] r : localisationRepo.findChildParentPairs()) {
            Long c = (Long) r[0], p = (Long) r[1];
            parentOf.put(c, p);
            kids.computeIfAbsent(p, k -> new ArrayList<>()).add(c);
        }

        if (!niv.isEmpty()) loc.addAll(localisationRepo.findIdsByNiveauIds(niv));
        Deque<Long> queue = new ArrayDeque<>(locKids);
        while (!queue.isEmpty()) for (Long c : kids.getOrDefault(queue.poll(), List.of())) if (loc.add(c)) queue.add(c);

        if (!prog.isEmpty()) act.addAll(activiteRepo.findIdsByProgrammeIds(prog));
        Set<Long> progVisibles = new HashSet<>(prog);
        if (!act.isEmpty()) progVisibles.addAll(activiteRepo.findProgrammeIdsByActiviteIds(act));
        if (!loc.isEmpty()) grp.addAll(groupementRepo.findIdsByLocalisations(loc));

        Set<Long> attrs = act.isEmpty() ? Set.of() : new HashSet<>(attributRepo.findIdsByActiviteIds(act));
        Set<Long> bens  = grp.isEmpty() ? Set.of() : new HashSet<>(beneficiaireRepo.findIdsByGroupementIds(grp));

        // Ancêtres des zones du périmètre : lisibles pour afficher province / région, jamais modifiables
        Set<Long> visibles = new HashSet<>(loc);
        for (Long id : loc) {
            Long p = parentOf.get(id);
            while (p != null && visibles.add(p)) p = parentOf.get(p);
        }
        return new Scope(false, progVisibles, act, attrs, loc, grp, bens, visibles);
    }

    public List<Localisation> localisationsAvecContexte(List<Localisation> l) {
        return keep(l, Localisation::getIdLocalisation, Scope::localisationsVisibles);
    }
    /* ═════════ Filtrage de listes ═════════ */

    private <T> List<T> keep(List<T> list, Function<T, Long> id, Function<Scope, Set<Long>> set) {
        Scope s = get();
        if (s.global()) return list;
        Set<Long> allowed = set.apply(s);
        return list.stream().filter(x -> allowed.contains(id.apply(x))).toList();
    }

    public List<Programme> programmes(List<Programme> l)      { return keep(l, Programme::getIdProgramme, Scope::programmes); }
    public List<Activite> activites(List<Activite> l)         { return keep(l, Activite::getIdActivite, Scope::activites); }
    public List<AttributDefinition> attributs(List<AttributDefinition> l) { return keep(l, AttributDefinition::getIdAttribut, Scope::attributs); }
    public List<Localisation> localisations(List<Localisation> l) { return keep(l, Localisation::getIdLocalisation, Scope::localisations); }
    public List<Groupement> groupements(List<Groupement> l)   { return keep(l, Groupement::getIdGroupement, Scope::groupements); }
    public List<Beneficiaire> beneficiaires(List<Beneficiaire> l) { return keep(l, Beneficiaire::getIdBeneficiaire, Scope::beneficiaires); }

    public List<ValeurAttribut> valeurs(List<ValeurAttribut> l) {
        Scope s = get();
        if (s.global()) return l;
        return l.stream().filter(v -> {
            if (!s.attributs().contains(v.getAttribut().getIdAttribut())) return false;
            if (v.getBeneficiaire() != null) return s.beneficiaires().contains(v.getBeneficiaire().getIdBeneficiaire());
            if (v.getGroupement() != null)   return s.groupements().contains(v.getGroupement().getIdGroupement());
            if (v.getLocalisation() != null) return s.localisations().contains(v.getLocalisation().getIdLocalisation());
            return true;   // valeur commune de l'activité
        }).toList();
    }

    /* ═════════ Garde-fous (403) pour les accès par ID et les écritures ═════════ */

    private void require(Function<Scope, Set<Long>> set, Long id, String what) {
        Scope s = get();
        if (!s.global() && !set.apply(s).contains(id)) {
            throw new AccessDeniedException(what + " hors de votre périmètre (id " + id + ")");
        }
    }

    public void requireProgramme(Long id)    { require(Scope::programmes, id, "Programme"); }
    public void requireActivite(Long id)     { require(Scope::activites, id, "Activité"); }
    public void requireLocalisation(Long id) { require(Scope::localisations, id, "Localisation"); }
    public void requireGroupement(Long id)   { require(Scope::groupements, id, "Groupement"); }
    public void requireBeneficiaire(Long id) { require(Scope::beneficiaires, id, "Bénéficiaire"); }

    public void requireAttribut(Long id) { require(Scope::attributs, id, "Attribut"); }

    public void requireValeur(ValeurAttribut v) {
        if (!valeurs(List.of(v)).contains(v)) throw new AccessDeniedException("Valeur hors de votre périmètre");
    }
}