package org.solohotseApi.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le profil par défaut ne doit jamais contenir de secret en clair : toute
 * propriété « sensible » doit être un placeholder d'environnement
 * {@code ${VAR}} ou {@code ${VAR:}} (défaut VIDE). Une valeur littérale
 * (ex. mot de passe par défaut) fait échouer ce test.
 */
class ConfigSecretsTest {

    private static final Pattern PLACEHOLDER_SANS_SECRET =
            Pattern.compile("^\\$\\{[A-Z0-9_]+:?\\}$");

    private static Properties props() throws IOException {
        Properties p = new Properties();
        try (InputStream in = ConfigSecretsTest.class.getResourceAsStream("/application.properties")) {
            assertThat(in).as("application.properties doit être présent sur le classpath").isNotNull();
            p.load(in);
        }
        return p;
    }

    private static boolean sensible(String cle) {
        String k = cle.toLowerCase();
        return k.contains("secret") || k.contains("password") || k.contains("passwd")
                || k.contains("access-key") || k.contains("api-key") || k.contains("token");
    }

    @Test
    void aucuneProprieteSensibleNePorteUneValeurLitterale() throws IOException {
        Properties p = props();
        assertThat(p).isNotEmpty();

        for (String cle : p.stringPropertyNames()) {
            if (!sensible(cle)) continue;
            String valeur = p.getProperty(cle);
            assertThat(valeur)
                    .as("La propriété sensible « %s » doit être un placeholder d'environnement "
                            + "sans valeur par défaut non vide", cle)
                    .matches(PLACEHOLDER_SANS_SECRET);
        }
    }

    @Test
    void lesSecretsCritiquesSontExclusivementDesVariablesDEnvironnement() throws IOException {
        Properties p = props();
        // JWT et OTP : pas même de défaut vide autorisé (le validateur de
        // démarrage exige une vraie valeur fournie par l'environnement).
        assertThat(p.getProperty("app.jwt.secret")).isEqualTo("${JWT_SECRET}");
        assertThat(p.getProperty("app.otp.secret")).isEqualTo("${OTP_SECRET}");
        // Mot de passe base de données : aucune valeur par défaut (pas de
        // « postgres » implicite).
        assertThat(p.getProperty("spring.datasource.password")).isEqualTo("${DB_PASSWORD}");
    }

    @Test
    void leProfilActifParDefautNEstPasLocal() throws IOException {
        Properties p = props();
        String defaut = p.getProperty("spring.profiles.active", "");
        // ni « local » en dur, ni « ${SPRING_PROFILES_ACTIVE:local} »
        assertThat(defaut).isNotEqualTo("local");
        assertThat(defaut).doesNotContain(":local");
    }
}
