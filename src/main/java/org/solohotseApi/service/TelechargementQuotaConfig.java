package org.solohotseApi.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Sélection du compteur de quota par propriété :
 * <ul>
 *   <li>{@code app.telechargement.compteur=memory} (défaut, aucune dépendance
 *       active) → {@link MemoireTelechargementCompteur} ;</li>
 *   <li>{@code app.telechargement.compteur=redis} → {@link RedisTelechargementCompteur}
 *       (exige un Redis joignable : spring.data.redis.* ou SPRING_DATA_REDIS_HOST).</li>
 * </ul>
 * Le déploiement par défaut est INCHANGÉ (memory) : Redis devient une
 * dépendance seulement si ops l'active explicitement.
 */
@Configuration
public class TelechargementQuotaConfig {

    @Bean
    @ConditionalOnProperty(name = "app.telechargement.compteur", havingValue = "memory", matchIfMissing = true)
    public TelechargementCompteur compteurMemoire(
            @Value("${app.telechargement.max-par-heure:60}") int maxParHeure) {
        return new MemoireTelechargementCompteur(maxParHeure);
    }

    @Bean
    @ConditionalOnProperty(name = "app.telechargement.compteur", havingValue = "redis")
    public TelechargementCompteur compteurRedis(
            StringRedisTemplate redis,
            @Value("${app.telechargement.max-par-heure:60}") int maxParHeure,
            @Value("${app.telechargement.compteur.redis.prefixe:quota:dl:}") String prefixe) {
        return new RedisTelechargementCompteur(redis, maxParHeure, prefixe);
    }
}
