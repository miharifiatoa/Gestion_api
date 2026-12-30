package org.solohotseApi.service;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Sélection du compteur de quota par propriété : {@code memory} (défaut,
 * déploiement inchangé) ou {@code redis} (plafond partagé, Redis requis).
 */
class TelechargementQuotaConfigTest {

    /** StringRedisTemplate n'est autocommis que par RedisAutoConfiguration : stub ici. */
    @Configuration(proxyBeanMethods = false)
    static class RedisStub {
        @Bean
        StringRedisTemplate stringRedisTemplate() {
            return mock(StringRedisTemplate.class);
        }
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TelechargementQuotaConfig.class, RedisStub.class);

    @Test
    void defaut_compteurMemoire_deploiementInchange() {
        runner.run(ctx -> assertThat(ctx).hasSingleBean(TelechargementCompteur.class)
                .getBean(TelechargementCompteur.class).isInstanceOf(MemoireTelechargementCompteur.class));
    }

    @Test
    void memory_explicite_compteurMemoire() {
        runner.withPropertyValues("app.telechargement.compteur=memory")
                .run(ctx -> assertThat(ctx).getBean(TelechargementCompteur.class)
                        .isInstanceOf(MemoireTelechargementCompteur.class));
    }

    @Test
    void redis_explicite_compteurRedis() {
        runner.withPropertyValues("app.telechargement.compteur=redis",
                        "app.telechargement.max-par-heure=7")
                .run(ctx -> assertThat(ctx).hasSingleBean(TelechargementCompteur.class)
                        .getBean(TelechargementCompteur.class).isInstanceOf(RedisTelechargementCompteur.class));
    }
}
