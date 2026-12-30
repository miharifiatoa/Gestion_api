package org.solohotseApi.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Quota applicatif de téléchargements par acteur (fenêtre glissante d'une
 * heure, en mémoire). Objectifs :
 * <ul>
 *   <li>limiter l'usure des URL signées MinIO et le trafic sortant ;</li>
 *   <li>retarder le scraping massif par un compte acheteur compromis.</li>
 * </ul>
 * Chaque instance compte indépendamment (le quota réel par acteur est au plus
 * celui-ci par instance derrière un répartiteur de charge) : garde-fou léger,
 * pas un compteur global distribué.
 */
@Service
public class TelechargementQuotaService {

    private final Map<Long, Deque<Instant>> hits = new ConcurrentHashMap<>();
    private final int maxParHeure;
    private static final Duration FENETRE = Duration.ofHours(1);

    public TelechargementQuotaService(
            @Value("${app.telechargement.max-par-heure:60}") int maxParHeure) {
        this.maxParHeure = Math.max(1, maxParHeure);
    }

    /**
     * Vérifie le quota de l'acteur pour la fenêtre courante et réserve un
     * téléchargement. Lève 429 si le plafond est atteint.
     */
    public void verifierEtReserver(Long idActeur) {
        if (idActeur == null) return;
        Instant limite = Instant.now().minus(FENETRE);
        Deque<Instant> file = hits.computeIfAbsent(idActeur, k -> new ArrayDeque<>());
        synchronized (file) {
            purger(file, limite);
            if (file.size() >= maxParHeure) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "Quota de téléchargements atteint (" + maxParHeure + " par heure). Réessayez plus tard.");
            }
            file.addLast(Instant.now());
        }
    }

    /** Nombre de téléchargements restants pour l'acteur dans la fenêtre courante (diagnostic/tests). */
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
