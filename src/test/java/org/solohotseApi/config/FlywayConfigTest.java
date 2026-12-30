package org.solohotseApi.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Migrations de schéma :
 * <ul>
 *   <li>le défaut de {@code ddl-auto} est VALIDATE (la production ne doit pas
 *       modifier son schéma derrière le dos de Flyway) ;</li>
 *   <li>Flyway démarre en baseline sur la base existante ;</li>
 *   <li>tous les scripts de {@code db/migration} suivent le nommage
 *       {@code V<version>__<nom>.sql} ;</li>
 *   <li>la dépendance Flyway est déclarée dans le pom.</li>
 * </ul>
 */
class FlywayConfigTest {

    private static final Pattern NOM_FLYWAY = Pattern.compile("^V.+__.+\\.sql$");

    private static Properties props() throws IOException {
        Properties p = new Properties();
        p.load(Files.newInputStream(Path.of("src/main/resources/application.properties")));
        return p;
    }

    @Test
    void ddlAutoParDefautEstValidate() throws IOException {
        assertThat(props().getProperty("spring.jpa.hibernate.ddl-auto"))
                .isEqualTo("${DDL_AUTO:validate}");
    }

    @Test
    void flywayBaselingeSurLaBaseExistante() throws IOException {
        Properties p = props();
        assertThat(p.getProperty("spring.flyway.baseline-on-migrate")).isEqualTo("true");
        // au-dessus des seeds pré-existants (V20250101*, dont les rôles)
        assertThat(p.getProperty("spring.flyway.baseline-version")).isEqualTo("${FLYWAY_BASELINE_VERSION:20250101_02}");
    }

    @Test
    void tousLesScriptsSuiventLeNommageFlyway() throws IOException {
        Resource[] scripts = new PathMatchingResourcePatternResolver()
                .getResources("classpath*:db/migration/*.sql");
        assertThat(scripts).isNotEmpty();
        for (Resource r : scripts) {
            assertThat(r.getFilename())
                    .as("Script de migration mal nommé (attendu V<version>__<nom>.sql)")
                    .matches(NOM_FLYWAY.pattern());
        }
    }

    @Test
    void laDependanceFlywayEstDeclaree() throws IOException {
        String pom = Files.readString(Path.of("pom.xml"));
        assertThat(pom).contains("<artifactId>flyway-core</artifactId>");
        assertThat(pom).contains("<artifactId>flyway-database-postgresql</artifactId>");
    }
}
