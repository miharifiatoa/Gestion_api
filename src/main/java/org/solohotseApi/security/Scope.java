package org.solohotseApi.security;

import java.util.Set;

public record Scope(
        boolean global,
        Set<Long> programmes, Set<Long> activites, Set<Long> attributs,
        Set<Long> localisations, Set<Long> groupements, Set<Long> beneficiaires,
        Set<Long> localisationsVisibles) {   // zones du périmètre + leurs ancêtres (affichage seul)

    public static Scope all() {
        return new Scope(true, Set.of(), Set.of(), Set.of(), Set.of(), Set.of(), Set.of(), Set.of());
    }
}