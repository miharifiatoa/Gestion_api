package org.solohotseApi.dto;

public record JwtResponse(
        String token,
        String type, // "Bearer"
        Long idActeur,
        String nomUtilisateur,
        String role,
        String nomComplet
) {}