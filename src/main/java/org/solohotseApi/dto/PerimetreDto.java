package org.solohotseApi.dto;

import java.util.List;

public record PerimetreDto(
        boolean global,
        List<Long> programmes,
        List<Long> localisations,
        List<Long> groupements,
        List<Long> niveaux,
        List<Long> activites
) {
    public static PerimetreDto globalAll() {
        return new PerimetreDto(true, List.of(), List.of(), List.of(), List.of(), List.of());
    }
}