package org.solohotseApi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record RegisterRequest(
        @NotBlank String nomUtilisateur,
        @NotBlank String motDePasse,
        @NotNull Long idRoleActeur,
        @NotNull Long idPersonne // ou directement objet Personne si tu veux créer en même temps
) {}