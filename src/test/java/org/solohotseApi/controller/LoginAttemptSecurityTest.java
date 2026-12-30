package org.solohotseApi.controller;

import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.*;
import org.solohotseApi.security.AuthResponseFactory;
import org.solohotseApi.security.LoginAttemptService;
import org.solohotseApi.service.AccesService;
import org.solohotseApi.service.FirstAdminService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Le service LoginAttemptService est désormais appelé lors du login :
 * après {@code app.login.max-attempts} échecs consécutifs, le compte est
 * verrouillé (HTTP 423). On utilise l'implémentation réelle (en mémoire).
 */
@WebMvcTest(controllers = AuthController.class)
@Import(LoginAttemptService.class)
@TestPropertySource(properties = "app.login.max-attempts=3")
class LoginAttemptSecurityTest extends BaseWebSecurityTest {

    @MockBean private ActeurAccesRepository acteurAccesRepository;
    @MockBean private RoleActeurRepository roleActeurRepository;
    @MockBean private PasswordResetTokenRepository tokenRepository;
    @MockBean private PasswordEncoder passwordEncoder;
    @MockBean private FirstAdminService firstAdminService;
    @MockBean private AuthResponseFactory authFactory;
    @MockBean private ApplicationEventPublisher events;
    @MockBean private AccesService accesService;

    @org.springframework.beans.factory.annotation.Autowired
    private LoginAttemptService loginAttempts;

    private Acteur acteurActifNonClient() {
        RoleActeur role = new RoleActeur();
        role.setCode("STAFF");
        role.setDesignationRole("Staff");
        Acteur a = new Acteur();
        a.setIdActeur(1L);
        a.setNomUtilisateur("staff");
        a.setActif(true);
        a.setRole(role);
        return a;
    }

    @Test
    void apresTroisEchecs_leCompteEstVerrouille() throws Exception {
        when(firstAdminService.isInitialized()).thenReturn(true);
        when(acteurRepository.findByNomUtilisateur(anyString()))
                .thenReturn(Optional.of(acteurActifNonClient()));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);

        String body = "{\"nomUtilisateur\":\"staff\",\"motDePasse\":\"faux\"}";

        // 2 échecs → 401
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());

        // 3e échec → verrouillage (423)
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isLocked());

        verify(loginAttempts, org.mockito.Mockito.times(3)).echec(anyString(), any(Integer.class));
    }

    @Test
    void loginReussi_reinitialiseLeCompteur() throws Exception {
        when(firstAdminService.isInitialized()).thenReturn(true);
        when(acteurRepository.findByNomUtilisateur(anyString()))
                .thenReturn(Optional.of(acteurActifNonClient()));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(true);
        when(authFactory.of(any(), any(Boolean.class), any(Map.class))).thenReturn(Map.of("token", "x"));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nomUtilisateur\":\"staff\",\"motDePasse\":\"bon\"}"))
                .andExpect(status().isOk());

        verify(loginAttempts).succes("staff");
    }
}
