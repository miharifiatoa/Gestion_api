package org.solohotseApi.service;

import org.solohotseApi.dto.AttributDefinitionDto;
import org.solohotseApi.dto.AttributDefinitionDto.Anomalie;
import org.solohotseApi.entity.AttributDefinition;

import java.util.List;

public interface AttributDefinitionService {
    AttributDefinitionDto create(Long idActivite, AttributDefinition in);
    AttributDefinitionDto getById(Long id);
    List<AttributDefinitionDto> getAll();
    List<AttributDefinitionDto> getByActivite(Long idActivite);
    AttributDefinitionDto update(Long id, AttributDefinition in);
    void delete(Long id);

    /** Valeurs existantes qui ne respectent plus type / format / bornes / choix. */
    List<Anomalie> valeursInvalides(Long id);

    /** Bénéficiaires des groupements participants sans valeur (attribut requis, portée BENEFICIAIRE). */
    List<Anomalie> manquants(Long id);
}