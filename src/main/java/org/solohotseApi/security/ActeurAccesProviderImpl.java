package org.solohotseApi.security;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.ActeurAccesRepository;
import org.solohotseApi.repository.ActeurRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ActeurAccesProviderImpl implements ActeurAccesProvider {

    private final ActeurRepository acteurRepo;
    private final ActeurAccesRepository accesRepo;

    @Override
    @Transactional(readOnly = true)
    public Acces load() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        // Non authentifié : aucun accès (et surtout pas global)
        if (auth == null || !(auth.getPrincipal() instanceof Long idActeur)) {
            return new Acces(false, List.of());
        }

        // Autorité « ALL » (utilisée dans vos @PreAuthorize) = administrateur = global
        if (auth.getAuthorities().stream().anyMatch(g -> "ALL".equals(g.getAuthority()))) {
            return new Acces(true, List.of());
        }

        Acteur acteur = acteurRepo.findById(idActeur).orElse(null);
        if (acteur == null) return new Acces(false, List.of());

        RoleActeur r = acteur.getRole();
        if (Boolean.TRUE.equals(r.getAccesGlobal())) return new Acces(true, List.of());

        boolean roleKids = Boolean.TRUE.equals(r.getIncludeChildren());
        List<AccesView> out = new ArrayList<>();

        // Rôle (sans expansion)
        r.getProgrammeIds().forEach(id -> out.add(new AccesView("PROGRAMME", id, false)));
        r.getLocalisationIds().forEach(id -> out.add(new AccesView("LOCALISATION", id, false)));
        r.getGroupementIds().forEach(id -> out.add(new AccesView("GROUPEMENT", id, false)));
        r.getNiveauIds().forEach(id -> out.add(new AccesView("NIVEAU", id, roleKids)));

        // Acteur (sans expansion)
        accesRepo.findByActeurIdActeur(idActeur).forEach(aa ->
                out.add(new AccesView(aa.getTypeAcces().name(), aa.getIdCible(),
                        Boolean.TRUE.equals(aa.getInclureEnfants()))));

        return new Acces(false, out);
    }
}