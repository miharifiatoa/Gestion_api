package org.solohotseApi;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.ActeurRepository;
import org.solohotseApi.security.JwtAuthenticationFilter;
import org.solohotseApi.security.JwtTokenProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Régression « LazyInitializationException: RoleActeur.permissions » en
 * production : le filtre JWT recharge l'acteur via
 * {@code ActeurRepository.findByIdWithRoleAndPersonne} puis lit
 * {@code role.permissions} **hors transaction** ({@code open-in-view=false}).
 * Si la requête du repository n'initialise pas la collection (graphe
 * FETCH de Spring Data : tout attribut non listé est LAZY, même un
 * {@code @ElementCollection(EAGER)}), chaque requête authentifiée plante.
 *
 * <p>Ce test tourne sur le PostgreSQL RÉEL du workflow CI, avec le vrai
 * repository et le vrai filtre : création JDBC (aucun effet JPA parasite),
 * lecture détachée, puis passage du filtre avec un vrai JWT.</p>
 */
@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=update")
class PermissionsHorsSessionIntegrationTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",
                () -> "jdbc:postgresql://" + env("IT_PG_HOST", "localhost") + ":" + env("IT_PG_PORT", "5432")
                        + "/" + env("IT_PG_DB", "gestion_it"));
        r.add("spring.datasource.username", () -> env("IT_PG_USER", "it"));
        r.add("spring.datasource.password", () -> env("IT_PG_PASSWORD", "it_secret"));
        r.add("app.jwt.secret", () -> "cle-jwt-integration-0123456789abcdef0123456789");
        r.add("app.otp.secret", () -> "otp-secret-integration-0123456789abcdef");
        r.add("minio.access-key", () -> "minio-integration");
        r.add("minio.secret-key", () -> "minio-secret-integration-0123456789");
        r.add("antivirus.enabled", () -> "false");
    }

    private static String env(String cle, String defaut) {
        String v = System.getenv(cle);
        return (v == null || v.isBlank()) ? defaut : v;
    }

    @BeforeAll
    static void exigerLeService() {
        assumeTrue(PostgresSchemaIntegrationTest.serviceDisponible(),
                "PostgreSQL d'intégration non fourni (IT_PG_HOST absent) : ignoré");
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired ActeurRepository acteurRepository;
    @Autowired JwtAuthenticationFilter filtreJwt;
    @Autowired JwtTokenProvider tokenProvider;

    @AfterEach
    void nettoyerContexte() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void permissionsAccessiblesHorsSessionEtFiltreJwtNePlantePas() throws Exception {
        String suffixe = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String codeRole = "LOT8" + suffixe.toUpperCase();
        String username = "lot8-" + suffixe;
        Long idRole = null, idPersonne = null, idActeur = null;
        try {
            idRole = jdbc.queryForObject(
                    "INSERT INTO role_acteur (code, designation_role, is_system, niveau_hierarchique, "
                            + "acces_global, include_children) VALUES (?, ?, false, 100, false, true) "
                            + "RETURNING id_role_acteur",
                    Long.class, codeRole, "Role lot8 " + suffixe);
            jdbc.update("INSERT INTO role_permissions (id_role_acteur, permission) "
                    + "VALUES (?, 'MEDIA_READ'), (?, 'AUDIT_READ')", idRole, idRole);
            idPersonne = jdbc.queryForObject(
                    "INSERT INTO personne (nom_complet) VALUES (?) RETURNING id_personne",
                    Long.class, "Lot8 Test");
            idActeur = jdbc.queryForObject(
                    "INSERT INTO acteur (nom_utilisateur, mot_de_passe, actif, id_role_acteur, id_personne) "
                            + "VALUES (?, 'x', true, ?, ?) RETURNING id_acteur",
                    Long.class, username, idRole, idPersonne);

            // 1) Lecture DÉTACHÉE (la transaction du repository est fermée) :
            //    c'est exactement l'accès du filtre JWT en production.
            Acteur detache = acteurRepository.findByIdWithRoleAndPersonne(idActeurFinal(idActeur))
                    .orElseThrow();
            assertThat(detache.getRole().getPermissions())
                    .as("Les permissions doivent être initialisées par la requête du repository")
                    .contains(RoleActeur.Permission.MEDIA_READ, RoleActeur.Permission.AUDIT_READ);

            // 2) Le filtre JWT réel, avec un vrai jeton, hors de toute transaction.
            String token = tokenProvider.generateToken(idActeur, username, "Lot8", codeRole, Set.of());
            MockHttpServletRequest requete = new MockHttpServletRequest("GET", "/api/x");
            requete.addHeader("Authorization", "Bearer " + token);
            filtreJwt.doFilter(requete, new MockHttpServletResponse(), (rq, rs) -> {});

            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            assertThat(auth).as("Le filtre doit authentifier l'acteur actif").isNotNull();
            assertThat(auth.getAuthorities())
                    .extracting("authority")
                    .contains("MEDIA_READ", "AUDIT_READ", codeRole, "ROLE_" + codeRole);
        } finally {
            if (idActeur != null) jdbc.update("DELETE FROM acteur WHERE id_acteur = ?", idActeur);
            if (idPersonne != null) jdbc.update("DELETE FROM personne WHERE id_personne = ?", idPersonne);
            if (idRole != null) {
                jdbc.update("DELETE FROM role_permissions WHERE id_role_acteur = ?", idRole);
                jdbc.update("DELETE FROM role_acteur WHERE id_role_acteur = ?", idRole);
            }
        }
    }
}
