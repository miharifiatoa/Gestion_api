package org.solohotseApi;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.ClassOrderer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestClassOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Tests d'intégration sur un PostgreSQL RÉEL — valident le chemin de démarrage
 * complet, impossible à tester sans base :
 * <ol>
 *   <li><b>Base fraîche + Flyway + ddl-auto=update</b> : les migrations gardées
 *       ne plantent pas, Hibernate crée le schéma complet, le rôle CLIENT est
 *       seedé, les colonnes des évolutions LOT 1/2 existent ;</li>
 *   <li><b>ddl-auto=validate (défaut production)</b> : le contexte démarre sur
 *       le schéma existant — Hibernate valide chaque entité contre le schéma
 *       réel (fumée du mode production).</li>
 * </ol>
 * La base est fournie par le service PostgreSQL du workflow CI (variables
 * IT_PG_*). Sans elles (ex. exécution locale sans base), les tests sont
 * proprement IGNORÉS — jamais en échec. Les classes imbriquées sont ordonnées
 * (A avant B) : le schéma est créé par A puis validé par B sur la MÊME base.
 */
@TestClassOrder(ClassOrderer.ClassName.class)
class PostgresSchemaIntegrationTest {

    private static String env(String cle, String defaut) {
        String v = System.getenv(cle);
        return (v == null || v.isBlank()) ? defaut : v;
    }

    /** Le workflow CI fournit IT_PG_HOST ; sans lui, tout le lot est ignoré. */
    static boolean serviceDisponible() {
        return System.getenv("IT_PG_HOST") != null && !System.getenv("IT_PG_HOST").isBlank();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry r) {
        String hote = env("IT_PG_HOST", "localhost");
        String port = env("IT_PG_PORT", "5432");
        String base = env("IT_PG_DB", "gestion_it");
        r.add("spring.datasource.url",
                () -> "jdbc:postgresql://" + hote + ":" + port + "/" + base);
        r.add("spring.datasource.username", () -> env("IT_PG_USER", "it"));
        r.add("spring.datasource.password", () -> env("IT_PG_PASSWORD", "it_secret"));
        // Secrets valides (SecretStartupValidator exige ≥ 32/16 caractères et
        // refuse les valeurs de démonstration).
        r.add("app.jwt.secret", () -> "cle-jwt-integration-0123456789abcdef0123456789");
        r.add("app.otp.secret", () -> "otp-secret-integration-0123456789abcdef");
        r.add("minio.access-key", () -> "minio-integration");
        r.add("minio.secret-key", () -> "minio-secret-integration-0123456789");
        r.add("antivirus.enabled", () -> "false");
    }

    private static void assertTable(JdbcTemplate jdbc, String table) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = ?",
                Integer.class, table);
        assertThat(n).as("La table « %s » doit exister", table).isEqualTo(1);
    }

    private static Set<String> colonnes(JdbcTemplate jdbc, String table) {
        return jdbc.queryForList(
                        "SELECT column_name FROM information_schema.columns WHERE table_name = ?",
                        String.class, table)
                .stream().collect(Collectors.toSet());
    }

    @Nested
    @SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=update")
    class A_DemarrageSurBaseFraiche {

        @BeforeAll
        static void exigerLeService() {
            assumeTrue(serviceDisponible(),
                    "PostgreSQL d'intégration non fourni (IT_PG_HOST absent) : ignoré");
        }

        @Autowired JdbcTemplate jdbc;

        @Test
        void leSchemaEstCreeLesMigrationsPoseesEtLeRoleClientSeede() {
            // 1. Flyway a posé ses 4 migrations gardées sans planter
            Integer migrations = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM flyway_schema_history WHERE success = true", Integer.class);
            assertThat(migrations).as("Migrations Flyway appliquées").isGreaterThanOrEqualTo(4);

            // 2. Hibernate a créé le schéma complet
            for (String t : List.of("acteur", "role_acteur", "media", "media_traitement",
                    "paiement", "commande", "commande_ligne", "panier",
                    "notification", "acteur_acces", "media_taxon")) {
                assertTable(jdbc, t);
            }

            // 3. Les colonnes des évolutions LOT 1/2 existent (créées depuis les entités)
            assertThat(colonnes(jdbc, "paiement")).contains("ref_transaction");
            assertThat(colonnes(jdbc, "media_traitement")).contains("demarre_le");

            // 4. Le rôle CLIENT est seedé par ClientRoleInitializer
            Integer clients = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM role_acteur WHERE code = 'CLIENT'", Integer.class);
            assertThat(clients).as("Rôle CLIENT seedé").isGreaterThanOrEqualTo(1);

            // 5. Seeds base fraîche (SeedInitializer, post-Hibernate) : taxons et rôles projet
            Integer taxons = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM media_taxon", Integer.class);
            assertThat(taxons).as("Taxons seedés (4 catégories + 7 natures)")
                    .isGreaterThanOrEqualTo(11);
            Integer rolesProjet = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM role_acteur WHERE code IN " +
                            "('CHEF_MISSION','COORDINATEUR_PROJET','RESPONSABLE_TECHNIQUE'," +
                            "'AGENT_TERRAIN','RESPONSABLE_FINANCIER','SUPERVISEUR_SE')", Integer.class);
            assertThat(rolesProjet).as("Rôles projet seedés").isEqualTo(6);
            Integer permissionsChef = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM role_permissions rp JOIN role_acteur r " +
                            "ON r.id_role_acteur = rp.id_role_acteur WHERE r.code = 'CHEF_MISSION'",
                    Integer.class);
            assertThat(permissionsChef).as("Permissions du rôle CHEF_MISSION seedées")
                    .isGreaterThanOrEqualTo(6);
        }
    }

    @Nested
    @SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
    class B_ValidationDuSchemaEnModeProduction {

        @BeforeAll
        static void exigerLeService() {
            assumeTrue(serviceDisponible(),
                    "PostgreSQL d'intégration non fourni (IT_PG_HOST absent) : ignoré");
        }

        @Autowired JdbcTemplate jdbc;

        @Test
        void leContexteDemarreEnModeValidateSurLeSchemaExistant() {
            // Le simple démarrage du contexte = Hibernate a VALIDÉ chaque entité
            // contre le schéma réel (défaut production DDL_AUTO=validate).
            Integer migrations = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM flyway_schema_history WHERE success = true", Integer.class);
            assertThat(migrations).isGreaterThanOrEqualTo(4);

            Integer tables = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = 'paiement'",
                    Integer.class);
            assertThat(tables).isEqualTo(1);
        }
    }
}
