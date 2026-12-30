package org.solohotseApi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Demande de réinitialisation")
public record ForgotPasswordRequest(
        @Schema(description = "Email de la personne", example = "admin@solohotse.mg")
        String email
) {}