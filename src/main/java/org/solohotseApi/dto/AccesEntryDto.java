package org.solohotseApi.dto;

import org.solohotseApi.entity.ActeurAcces;

public record AccesEntryDto(
        Long idAcces,
        ActeurAcces.TypeAcces typeAcces,
        Long idCible,
        Boolean inclureEnfants,
        String libelle,           // rempli par le service si possible
        String source             // "ROLE" ou "ACTEUR"
) {}