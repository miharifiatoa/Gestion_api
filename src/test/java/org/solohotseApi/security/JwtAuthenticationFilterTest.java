package org.solohotseApi.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.ActeurRepository;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Le filtre JWT doit recharger l'acteur en base :
 * - un compte désactivé ne garde PAS ses droits ;
 * - les autorités sont reconstruites à partir du rôle courant (modification
 *   de permissions s'applique immédiatement).
 */
class JwtAuthenticationFilterTest {

    private final JwtTokenProvider tokenProvider =
            new JwtTokenProvider("test-secret-pour-les-tests-securises-0123456789", 3_600_000L);
    private final ActeurRepository acteurRepository = mock(ActeurRepository.class);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(tokenProvider, acteurRepository);

    @BeforeEach
    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private Acteur acteur(boolean actif, String roleCode, Set<RoleActeur.Permission> perms) {
        RoleActeur role = new RoleActeur();
        role.setCode(roleCode);
        role.setDesignationRole(roleCode);
        role.setPermissions(perms);
        Acteur a = new Acteur();
        a.setIdActeur(1L);
        a.setNomUtilisateur("staff");
        a.setActif(actif);
        a.setRole(role);
        return a;
    }

    private MockHttpServletRequest reqWithToken(String token) {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/x");
        req.addHeader("Authorization", "Bearer " + token);
        return req;
    }

    private void run(MockHttpServletRequest req) throws Exception {
        filter.doFilter(req, new MockHttpServletResponse(), (rq, rs) -> {});
    }

    @Test
    void compteDesactive_neGardePasLesDroits() throws Exception {
        String token = tokenProvider.generateToken(1L, "staff", "Staff", "STAFF", Set.of("ALL"));
        when(acteurRepository.findByIdWithRoleAndPersonne(1L))
                .thenReturn(Optional.of(acteur(false, "STAFF", Set.of(RoleActeur.Permission.ALL))));

        run(reqWithToken(token));

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void acteurActif_estAuthenticated() throws Exception {
        String token = tokenProvider.generateToken(1L, "staff", "Staff", "STAFF", Set.of("ALL"));
        when(acteurRepository.findByIdWithRoleAndPersonne(1L))
                .thenReturn(Optional.of(acteur(true, "STAFF", Set.of(RoleActeur.Permission.ALL))));

        run(reqWithToken(token));

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getPrincipal()).isEqualTo(1L);
    }

    @Test
    void permissionsModifieesEnBase_sAppliquentImmediatement() throws Exception {
        String token = tokenProvider.generateToken(1L, "staff", "Staff", "STAFF", Set.of("ALL"));
        // le rôle en base n'a plus MEDIA_WRITE
        when(acteurRepository.findByIdWithRoleAndPersonne(1L))
                .thenReturn(Optional.of(acteur(true, "STAFF", Set.of(RoleActeur.Permission.MEDIA_READ))));

        run(reqWithToken(token));

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getAuthorities())
                .extracting("authority")
                .contains("MEDIA_READ")
                .doesNotContain("MEDIA_WRITE")
                .contains("STAFF", "ROLE_STAFF");
    }

    @Test
    void acteurInexistant_neGardePasLesDroits() throws Exception {
        String token = tokenProvider.generateToken(99L, "ghost", "Ghost", "STAFF", Set.of("ALL"));
        when(acteurRepository.findByIdWithRoleAndPersonne(any())).thenReturn(Optional.empty());

        run(reqWithToken(token));

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void jetonEmisAvantChangementMotDePasse_estRevoque() throws Exception {
        // Jeton d'origine : tv=0 (ancien 5-args). L'acteur a depuis changé de mot de passe : tv=1.
        String token = tokenProvider.generateToken(1L, "staff", "Staff", "STAFF", Set.of("ALL"));
        Acteur a = acteur(true, "STAFF", Set.of(RoleActeur.Permission.ALL));
        a.setTokenVersion(1);
        when(acteurRepository.findByIdWithRoleAndPersonne(1L)).thenReturn(Optional.of(a));

        run(reqWithToken(token));

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void jetonReEmisApresChangementMotDePasse_passe() throws Exception {
        Acteur a = acteur(true, "STAFF", Set.of(RoleActeur.Permission.ALL));
        a.setTokenVersion(1);
        when(acteurRepository.findByIdWithRoleAndPersonne(1L)).thenReturn(Optional.of(a));
        String token = tokenProvider.generateToken(1L, "staff", "Staff", "STAFF", Set.of("ALL"), 1);

        run(reqWithToken(token));

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }

    @Test
    void jetonSansClaimTv_compatibleAvecActeurJamaisModifie() throws Exception {
        // Compatibilité : jetons émis avant le déploiement (sans tv) restent valides
        // tant que le mot de passe n'a pas changé (tokenVersion reste 0).
        String token = tokenProvider.generateToken(1L, "staff", "Staff", "STAFF", Set.of("ALL"));
        when(acteurRepository.findByIdWithRoleAndPersonne(1L))
                .thenReturn(Optional.of(acteur(true, "STAFF", Set.of(RoleActeur.Permission.ALL))));

        run(reqWithToken(token));

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }
}
