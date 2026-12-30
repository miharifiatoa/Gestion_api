package org.solohotseApi;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.solohotseApi.service.RedisTelechargementCompteur;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Compteur de quota Redis sur un Redis RÉEL (service du workflow CI, comme le
 * PostgreSQL d'intégration). Vérifie : plafond partagé, isolation par acteur,
 * TTL de la clé, remise du quota quand la fenêtre glisse. Sans
 * {@code IT_REDIS_HOST} (local), le test est proprement ignoré.
 */
class RedisQuotaIntegrationTest {

    private static String hote;
    private static int port;

    private static boolean serviceDisponible() {
        String h = System.getenv("IT_REDIS_HOST");
        if (h == null || h.isBlank()) return false;
        hote = h;
        String p = System.getenv("IT_REDIS_PORT");
        port = (p == null || p.isBlank()) ? 6379 : Integer.parseInt(p);
        try (var socket = new java.net.Socket()) {
            socket.connect(new java.net.InetSocketAddress(hote, port), 2000);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @BeforeAll
    static void exigerLeService() {
        assumeTrue(serviceDisponible(), "Redis d'intégration non fourni (IT_REDIS_HOST absent) : ignoré");
    }

    @Test
    void plafondPartage_isolationParActeur_ttl_fenetreGlissante() {
        LettuceConnectionFactory fabrique = new LettuceConnectionFactory(hote, port);
        fabrique.afterPropertiesSet();
        StringRedisTemplate redis = new StringRedisTemplate(fabrique);
        redis.afterPropertiesSet();
        try {
            String prefixe = "test:quota:" + UUID.randomUUID() + ":";
            RedisTelechargementCompteur compteur = new RedisTelechargementCompteur(redis, 2, prefixe);

            // Plafond : 2 réservations passent, la 3e est refusée
            assertThat(compteur.essayerReserver(1L)).isTrue();
            assertThat(compteur.essayerReserver(1L)).isTrue();
            assertThat(compteur.essayerReserver(1L)).isFalse();
            assertThat(compteur.restants(1L)).isZero();

            // Isolation par acteur
            assertThat(compteur.essayerReserver(2L)).isTrue();
            assertThat(compteur.restants(2L)).isEqualTo(1);

            // TTL posé (pas de fuite mémoire pour les acteurs inactifs)
            Long ttl = redis.getExpire(prefixe + "1");
            assertThat(ttl).isNotNull().isPositive();

            // Fenêtre glissante : une entrée sortie de la fenêtre libère le quota
            redis.delete(prefixe + "1");
            redis.opsForZSet().add(prefixe + "1", "ancienne",
                    System.currentTimeMillis() - Duration.ofHours(2).toMillis());
            assertThat(compteur.essayerReserver(1L)).isTrue();
        } finally {
            fabrique.stop();
        }
    }
}
