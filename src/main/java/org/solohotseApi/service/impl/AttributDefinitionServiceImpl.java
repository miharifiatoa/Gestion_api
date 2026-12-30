package org.solohotseApi.service.impl;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.AttributDefinitionDto;
import org.solohotseApi.dto.AttributDefinitionDto.Anomalie;
import org.solohotseApi.entity.Activite;
import org.solohotseApi.entity.AttributDefinition;
import org.solohotseApi.entity.AttributDefinition.Portee;
import org.solohotseApi.entity.ValeurAttribut;
import org.solohotseApi.repository.ActiviteRepository;
import org.solohotseApi.repository.AttributDefinitionRepository;
import org.solohotseApi.service.AttributDefinitionService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class AttributDefinitionServiceImpl implements AttributDefinitionService {

    private final AttributDefinitionRepository repository;
    private final ActiviteRepository activiteRepository;

    /* ═════════ Écriture ═════════ */

    @Override
    public AttributDefinitionDto create(Long idActivite, AttributDefinition in) {
        Activite activite = activiteRepository.findById(idActivite)
                .orElseThrow(() -> notFound("Activité introuvable : " + idActivite));

        AttributDefinition a = new AttributDefinition();
        copy(in, a);
        a.setIdAttribut(null);
        a.setActivite(activite);

        valider(a);
        if (a.getNomAttribut() != null
                && repository.existsByActiviteIdActiviteAndNomAttributIgnoreCase(idActivite, a.getNomAttribut())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cet attribut existe déjà pour cette activité.");
        }
        return AttributDefinitionDto.from(repository.save(a));
    }

    @Override
    public AttributDefinitionDto update(Long id, AttributDefinition in) {
        AttributDefinition a = find(id);
        copy(in, a);                       // l'activité et les valeurs ne changent pas
        valider(a);

        Long idActivite = a.getActivite() == null ? null : a.getActivite().getIdActivite();
        if (idActivite != null && a.getNomAttribut() != null
                && repository.existsByActiviteIdActiviteAndNomAttributIgnoreCaseAndIdAttributNot(
                idActivite, a.getNomAttribut(), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cet attribut existe déjà pour cette activité.");
        }
        return AttributDefinitionDto.from(repository.save(a));
    }

    @Override
    public void delete(Long id) {
        repository.delete(find(id));       // cascade ALL + orphanRemoval sur les valeurs
    }

    /* ═════════ Lecture ═════════ */

    @Override
    @Transactional(readOnly = true)
    public AttributDefinitionDto getById(Long id) {
        return AttributDefinitionDto.from(find(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AttributDefinitionDto> getAll() {
        return repository.findAllWithActivite().stream().map(AttributDefinitionDto::from).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AttributDefinitionDto> getByActivite(Long idActivite) {
        return repository.findByActiviteIdActiviteWithActivite(idActivite)
                .stream().map(AttributDefinitionDto::from).toList();
    }

    /* ═════════ Contrôles de qualité ═════════ */

    @Override
    @Transactional(readOnly = true)
    public List<Anomalie> valeursInvalides(Long id) {
        AttributDefinition a = repository.findByIdWithRelations(id)
                .orElseThrow(() -> notFound("Attribut introuvable : " + id));
        List<Anomalie> out = new ArrayList<>();
        for (ValeurAttribut v : a.getValeurs()) {
            String err = a.validerValeur(v.getValeur());
            if (err != null) {
                Long bid = v.getBeneficiaire() == null ? null : v.getBeneficiaire().getIdBeneficiaire();
                out.add(new Anomalie(bid, v.getIdValeur(), v.getValeur(), err));
            }
        }
        return out;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Anomalie> manquants(Long id) {
        AttributDefinition a = find(id);
        if (!Boolean.TRUE.equals(a.getRequis()) || a.getPortee() != Portee.BENEFICIAIRE || a.getActivite() == null) {
            return List.of();
        }
        return repository.idsBeneficiairesSansValeur(a.getActivite().getIdActivite(), id).stream()
                .map(bid -> new Anomalie(bid, null, null, "« " + a.getNomAttribut() + " » est obligatoire."))
                .toList();
    }

    /* ═════════ Helpers ═════════ */

    private AttributDefinition find(Long id) {
        return repository.findById(id).orElseThrow(() -> notFound("Attribut introuvable : " + id));
    }

    private static ResponseStatusException notFound(String m) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, m);
    }

    /** Recopie les champs modifiables (jamais id, activité ni valeurs). */
    private static void copy(AttributDefinition from, AttributDefinition to) {
        to.setNomAttribut(from.getNomAttribut() == null ? null : from.getNomAttribut().trim());
        to.setTypeTitre(from.getTypeTitre());
        to.setTitreDate(from.getTitreDate());
        to.setTypeDonnee(from.getTypeDonnee());
        to.setFormat(from.getFormat());
        to.setOptions(from.getOptions());
        to.setValeurMin(from.getValeurMin());
        to.setValeurMax(from.getValeurMax());
        to.setRequis(from.getRequis());
        to.setPortee(from.getPortee());
    }

    /** Applique les règles de l'entité et les convertit en 400. */
    private static void valider(AttributDefinition a) {
        try {
            a.normaliser();
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }
}