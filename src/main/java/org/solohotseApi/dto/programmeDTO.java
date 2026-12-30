package org.solohotseApi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.solohotseApi.entity.TypeDonnee;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class programmeDTO {
    // REQUEST - pour le POST
    public record ProgrammeCreateRequest(
            @NotBlank @Schema(example = "Programme Riziculture") String nomProgramme,
            @Schema(example = "Formation des producteurs") String description,
            String collaborateur,
            @NotNull LocalDate dateDebut,
            @Positive Integer dureeEnJours
    ) {}

    public record ActiviteCreateRequest(
            @NotBlank String nomActivite,
            String typeActivite,
            String objectifActivite
    ) {}

    public record AttributDefinitionCreateRequest(
            @NotBlank String nomAttribut,
            @NotNull TypeDonnee typeDonnee
    ) {}

    public record ValeurAttributCreateRequest(
            @NotBlank String valeur
    ) {}

    // RESPONSE - pour le GET
    public record ProgrammeResponse(
            Long idProgramme, String nomProgramme, String description,
            String collaborateur, LocalDate dateDebut, Integer dureeEnJours,
            List<ActiviteResponse> activites
    ) {}

    public record ActiviteResponse(
            Long idActivite, String nomActivite, String typeActivite,
            String objectifActivite,
            List<AttributDefinitionResponse> attributDefinitions
    ) {}

    public record AttributDefinitionResponse(
            Long idAttribut, String nomAttribut, TypeDonnee typeDonnee,
            List<ValeurAttributResponse> valeurs
    ) {}

    public record ValeurAttributResponse(
            Long idValeur, String valeur, LocalDateTime dateSaisie
    ) {}
}
