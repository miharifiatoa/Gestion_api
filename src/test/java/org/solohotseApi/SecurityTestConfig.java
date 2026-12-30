package org.solohotseApi;

import org.solohotseApi.security.JwtTokenProvider;
import org.solohotseApi.security.LoginAttemptService;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Fournit un {@link JwtTokenProvider} réel (secret de test) afin que les tests
 * puissent générer et valider de vrais jetons JWT via le filtre d'authentification,
 * ainsi un {@link LoginAttemptService} réel pour les contrôleurs d'auth.
 */
@TestConfiguration
public class SecurityTestConfig {

    public static final String SECRET = "test-secret-pour-les-tests-securises-0123456789";

    @Bean
    public JwtTokenProvider jwtTokenProvider() {
        return new JwtTokenProvider(SECRET, 3_600_000L);
    }

    @Bean
    public LoginAttemptService loginAttemptService() {
        return new LoginAttemptService();
    }
}
