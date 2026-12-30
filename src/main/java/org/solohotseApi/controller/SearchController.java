package org.solohotseApi.controller;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.media.MediaDto;
import org.solohotseApi.repository.*;
import org.solohotseApi.security.Roles;
import org.solohotseApi.security.Scope;
import org.solohotseApi.security.ScopeService;
import org.solohotseApi.service.MediaSearchService;
import org.solohotseApi.specification.SearchSpecs;
import org.solohotseApi.web.Pageables;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/search")
@RequiredArgsConstructor
public class SearchController {

    private final ProgrammeRepository programmeRepo;
    private final ActiviteRepository activiteRepo;
    private final AttributDefinitionRepository attributRepo;
    private final ValeurAttributRepository valeurRepo;
    private final NiveauLocalisationRepository niveauRepo;
    private final LocalisationRepository localisationRepo;
    private final GroupementRepository groupementRepo;
    private final BeneficiaireRepository beneficiaireRepo;
    private final MediaSearchService mediaSearchService;
    private final ScopeService scope;

    @GetMapping("/programmes")
    public Page<?> searchProg(@RequestParam(required=false) String nom, @RequestParam(required=false) String collaborateur, @RequestParam(required=false) String description, Pageable pageable) {
        pageable = Pageables.borne(pageable, 50);
        Scope s = scope.get();
        return programmeRepo.findAll(
                SearchSpecs.programme(nom, collaborateur, description)
                        .and(SearchSpecs.scoped(s.global(), s.programmes(), "idProgramme")), pageable);
    }

    @GetMapping("/activites")
    public Page<?> searchAct(@RequestParam(required=false) String nom, @RequestParam(required=false) String type, @RequestParam(required=false) String programme, Pageable pageable) {
        pageable = Pageables.borne(pageable, 50);
        Scope s = scope.get();
        return activiteRepo.findAll(
                SearchSpecs.activite(nom, type, programme)
                        .and(SearchSpecs.scoped(s.global(), s.activites(), "idActivite")), pageable);
    }

    @GetMapping("/attributs")
    public Page<?> searchAttr(@RequestParam(required=false) String nom, @RequestParam(required=false) String type, @RequestParam(required=false) String activite, Pageable pageable) {
        pageable = Pageables.borne(pageable, 50);
        Scope s = scope.get();
        return attributRepo.findAll(
                SearchSpecs.attribut(nom, type, activite)
                        .and(SearchSpecs.scoped(s.global(), s.attributs(), "idAttribut")), pageable);
    }

    @GetMapping("/valeurs")
    public Page<?> searchVal(@RequestParam(required=false) String valeur, @RequestParam(required=false) String attribut, Pageable pageable) {
        pageable = Pageables.borne(pageable, 50);
        Scope s = scope.get();
        return valeurRepo.findAll(
                SearchSpecs.valeur(valeur, attribut)
                        .and(SearchSpecs.scoped(s.global(), s.attributs(), "attribut", "idAttribut")), pageable);
    }

    @GetMapping("/niveaux")
    public Page<?> searchNiv(@RequestParam(required=false) String nom, Pageable pageable) {
        pageable = Pageables.borne(pageable, 50);
        return niveauRepo.findAll(SearchSpecs.niveau(nom), pageable);   // nomenclature : non filtrée
    }

    @GetMapping("/localisations")
    public Page<?> searchLoc(@RequestParam(required=false) String nom, @RequestParam(required=false) String niveau, Pageable pageable) {
        pageable = Pageables.borne(pageable, 50);
        Scope s = scope.get();
        return localisationRepo.findAll(
                SearchSpecs.localisation(nom, niveau)
                        .and(SearchSpecs.scoped(s.global(), s.localisations(), "idLocalisation")), pageable);
    }

    @GetMapping("/groupements")
    public Page<?> searchGroup(@RequestParam(required=false) String nom, @RequestParam(required=false) String localisation, Pageable pageable) {
        pageable = Pageables.borne(pageable, 50);
        Scope s = scope.get();
        return groupementRepo.findAll(
                SearchSpecs.groupement(nom, localisation)
                        .and(SearchSpecs.scoped(s.global(), s.groupements(), "idGroupement")), pageable);
    }

    @GetMapping("/beneficiaires")
    public Page<?> searchBen(@RequestParam(required=false) String code, @RequestParam(required=false) String groupement, @RequestParam(required=false) String localisation, Pageable pageable) {
        pageable = Pageables.borne(pageable, 50);
        Scope s = scope.get();
        return beneficiaireRepo.findAll(
                SearchSpecs.beneficiaire(code, groupement, localisation)
                        .and(SearchSpecs.scoped(s.global(), s.beneficiaires(), "idBeneficiaire")), pageable);
    }

    @GetMapping("/medias")
    public Page<MediaDto> searchMedias(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String titre,
            @RequestParam(required = false) String auteur,
            @RequestParam(required = false) String typeMedia,
            @RequestParam(required = false) String statut,
            @RequestParam(required = false) Long idEntite,
            @RequestParam(required = false) String typeEntite,
            Pageable pageable
    ) {
        pageable = Pageables.borne(pageable, 50);
        // Contrainte de sécurité : pour les non-staff (anonyme / client), on force
        // statut = PRET et on ignore le filtre statut fourni. Le mapper stripe
        // ensuite GPS / OCR / clés de stockage / indicateurs mineur & consentement.
        boolean staff = Roles.isStaff();
        Specification<org.solohotseApi.entity.Media> spec = SearchSpecs.media(
                q, titre, auteur, typeMedia, staff ? statut : null, idEntite, typeEntite);
        if (!staff) {
            spec = spec.and(SearchSpecs.pretOnly());
        }
        return mediaSearchService.search(spec, pageable, !staff);
    }
}