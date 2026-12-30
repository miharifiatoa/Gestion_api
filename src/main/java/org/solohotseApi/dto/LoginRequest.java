package org.solohotseApi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Requête de connexion")
public record LoginRequest(
        @Schema(description = "Nom d'utilisateur", example = "admin")
        String nomUtilisateur,

        @Schema(description = "Mot de passe", example = "admin")
        String motDePasse
) {}