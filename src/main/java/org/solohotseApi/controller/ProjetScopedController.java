package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.PerimetreDto;
import org.solohotseApi.entity.Activite;
import org.solohotseApi.entity.Programme;
import org.solohotseApi.repository.ActiviteRepository;
import org.solohotseApi.repository.ProgrammeRepository;
import org.solohotseApi.service.AccesService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/mon-espace")
@RequiredArgsConstructor
@Tag(name = "MonEspace", description = "Vues filtrées par périmètre pour coordinateurs / chefs de mission")
public class ProjetScopedController {

    private final AccesService acces;
    private final ProgrammeRepository progRepo;
    private final ActiviteRepository actRepo;

    @GetMapping("/perimetre")
    public ResponseEntity<PerimetreDto> perimetre(@AuthenticationPrincipal Long me) {
        return ResponseEntity.ok(acces.resolveEffectif(me));
    }

    @GetMapping("/programmes")
    public ResponseEntity<List<Programme>> mesProgrammes(@AuthenticationPrincipal Long me) {
        PerimetreDto p = acces.resolveEffectif(me);
        if (p.global()) return ResponseEntity.ok(progRepo.findAll());
        return ResponseEntity.ok(progRepo.findAllById(p.programmes()));
    }

    @GetMapping("/activites")
    public ResponseEntity<List<Activite>> mesActivites(@AuthenticationPrincipal Long me) {
        PerimetreDto p = acces.resolveEffectif(me);
        if (p.global()) return ResponseEntity.ok(actRepo.findAll());
        return ResponseEntity.ok(actRepo.findAllById(p.activites()));
    }
}