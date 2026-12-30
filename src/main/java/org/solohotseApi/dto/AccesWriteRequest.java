package org.solohotseApi.dto;

import jakarta.validation.constraints.NotNull;
import org.solohotseApi.entity.ActeurAcces;

public record AccesWriteRequest(
        @NotNull ActeurAcces.TypeAcces typeAcces,
        @NotNull Long idCible,
        Boolean inclureEnfants
) {}