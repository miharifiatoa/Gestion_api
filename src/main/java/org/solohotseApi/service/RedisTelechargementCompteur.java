package org.solohotseApi.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Compteur de quota DISTRIBUÉ sur Redis ({@code app.telechargement.compteur=redis}) :
 * ZSet par acteur (score = epoch millisecondes), fenêtre glissante d'une heure,
 * plafond partagé par TOUTES les instances derrière le répartiteur de charge.
 *
 * <p>La réservation est ATOMIQUE (script Lua : purge + comptage + ajout en un
 * seul appel côté serveur Redis) — pas de course check-then-act entre instances.
 * La clé expire au-delà de la fenêtre (pas de fuite mémoire pour les acteurs
 * inactifs).</p>
 */
public class RedisTelechargementCompteur implements TelechargementCompteur {

    private static final Duration FENETRE = Duration.ofHours(1);

    /** ARGV : 1=limite(purge) 2=plafond 3=score(now) 4=membre unique 5=TTL ms. Retour : 1 réservé, 0 refusé. */
    private static final String LUA = """
            redis.call('ZREMRANGEBYSCORE', KEYS[1], 0, ARGV[1])
            if redis.call('ZCARD', KEYS[1]) >= tonumber(ARGV[2]) then
              return 0
            end
            redis.call('ZADD', KEYS[1], ARGV[3], ARGV[4])
            redis.call('PEXPIRE', KEYS[1], ARGV[5])
            return 1
            """;

    private final StringRedisTemplate redis;
    private final int maxParHeure;
    private final String prefixe;
    private final DefaultRedisScript<Long> script = new DefaultRedisScript<>(LUA, Long.class);

    public RedisTelechargementCompteur(StringRedisTemplate redis, int maxParHeure, String prefixe) {
        this.redis = redis;
        this.maxParHeure = Math.max(1, maxParHeure);
        this.prefixe = (prefixe == null || prefixe.isBlank()) ? "quota:dl:" : prefixe;
    }

    @Override
    public boolean essayerReserver(Long idActeur) {
        if (idActeur == null) return true;
        long maintenant = System.currentTimeMillis();
        Long rep = redis.execute(script,
                List.of(prefixe + idActeur),
                String.valueOf(maintenant - FENETRE.toMillis()),
                String.valueOf(maxParHeure),
                String.valueOf(maintenant),
                maintenant + ":" + UUID.randomUUID(),
                String.valueOf(FENETRE.toMillis() + 60_000));
        return rep != null && rep == 1L;
    }

    @Override
    public int restants(Long idActeur) {
        if (idActeur == null) return maxParHeure;
        String cle = prefixe + idActeur;
        redis.opsForZSet().removeRangeByScore(cle, 0, System.currentTimeMillis() - FENETRE.toMillis());
        Long nb = redis.opsForZSet().zCard(cle);
        return Math.max(0, maxParHeure - (nb == null ? 0 : nb.intValue()));
    }
}
