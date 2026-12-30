package org.solohotseApi.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Compteur de quota EN MÉMOIRE (défaut, {@code app.telechargement.compteur=memory}) :
 * fenêtre glissante d'une heure par acteur, sans dépendance externe.
 * Chaque instance compte indépendamment — derrière un répartiteur de charge à
 * N instances le plafond réel par acteur est au plus N × max-par-heure ; pour
 * un plafond global exact, activer {@link RedisTelechargementCompteur}.
 */
public class MemoireTelechargementCompteur implements TelechargementCompteur {

    private final Map<Long, Deque<Instant>> hits = new ConcurrentHashMap<>();
    private final int maxParHeure;
    private static final Duration FENETRE = Duration.ofHours(1);

    public MemoireTelechargementCompteur(int maxParHeure) {
        this.maxParHeure = Math.max(1, maxParHeure);
    }

    @Override
    public boolean essayerReserver(Long idActeur) {
        if (idActeur == null) return true;
        Instant limite = Instant.now().minus(FENETRE);
        Deque<Instant> file = hits.computeIfAbsent(idActeur, k -> new ArrayDeque<>());
        synchronized (file) {
            purger(file, limite);
            if (file.size() >= maxParHeure) return false;
            file.addLast(Instant.now());
            return true;
        }
    }

    @Override
    public int restants(Long idActeur) {
        Deque<Instant> file = hits.get(idActeur);
        if (file == null) return maxParHeure;
        synchronized (file) {
            purger(file, Instant.now().minus(FENETRE));
            return Math.max(0, maxParHeure - file.size());
        }
    }

    private static void purger(Deque<Instant> file, Instant limite) {
        while (!file.isEmpty() && file.peekFirst().isBefore(limite)) {
            file.pollFirst();
        }
    }
}
