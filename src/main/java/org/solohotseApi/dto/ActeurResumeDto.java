package org.solohotseApi.dto;

public record ActeurResumeDto(
        Long idActeur,
        String nomUtilisateur,
        String nomComplet,
        String email,
        String roleCode,
        String roleDesignation,
        Boolean actif,
        Boolean accesGlobal
) {}