package org.solohotseApi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Réinitialisation du mot de passe")
public record ResetPasswordRequest(
        @Schema(description = "Token reçu par email", example = "a1b2c3d4-...")
        String token,

        @Schema(description = "Nouveau mot de passe", example = "nouveauMotDePasse123")
        String nouveauMotDePasse
) {}