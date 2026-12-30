package org.solohotseApi;

import org.solohotseApi.security.JwtAuthenticationFilter;
import org.solohotseApi.security.JwtTokenProvider;
import org.solohotseApi.security.SecurityConfig;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Annotation de test combinant la couche web sécurisée réelle (SecurityConfig + filtre JWT)
 * et les propriétés minimales requises par les beans de l'application.
 *
 * <p>Les contrôleurs à tester sont déclarés via {@code @WebMvcTest(controllers = …)}
 * sur la classe de test, cette annotation apporte le reste.</p>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, SecurityTestConfig.class,
        org.solohotseApi.security.AccesGuard.class,
        org.solohotseApi.i18n.Messages.class,    // dépendance du GlobalExceptionHandler (advice chargé en tranche web)
        org.solohotseApi.config.I18nConfig.class}) // LocaleResolver à défaut FR (sinon JVM en_US → anglais)
@TestPropertySource(properties = {
        "app.jwt.secret=test-secret-pour-les-tests-securises-0123456789",
        "app.otp.secret=test-otp-secret-pour-les-tests-securises-0123456789",
        "minio.bucket=test-bucket",
        "minio.signed-url-expiry-minutes=15",
        "app.upload.max-size-mb=50",
        "app.swagger.public=false",
        "app.bootstrap.secret=test-bootstrap-secret-value",
        "app.login.max-attempts=3",
        "app.security.insecure-skip-validation=true"
})
public @interface SecurityWebTest {
}
