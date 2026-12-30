package org.solohotseApi.controller;

import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.repository.*;
import org.solohotseApi.security.AuthResponseFactory;
import org.solohotseApi.service.AccesService;
import org.solohotseApi.service.FirstAdminService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Le bootstrap du premier admin-sys (admin/admin) doit être protégé par un
 * secret d'environnement : sans le header X-Bootstrap-Secret valide, l'init
 * et le bootstrap implicite en login sont refusés (403).
 */
@WebMvcTest(controllers = AuthController.class)
class BootstrapAdminSecurityTest extends BaseWebSecurityTest {

    @MockBean private ActeurRepository acteurRepository;
    @MockBean private ActeurAccesRepository acteurAccesRepository;
    @MockBean private RoleActeurRepository roleActeurRepository;
    @MockBean private PasswordResetTokenRepository tokenRepository;
    @MockBean private PasswordEncoder passwordEncoder;
    @MockBean private FirstAdminService firstAdminService;
    @MockBean private AuthResponseFactory authFactory;
    @MockBean private ApplicationEventPublisher events;
    @MockBean private AccesService accesService;

    private static final String SECRET = "test-bootstrap-secret-value";

    @Test
    void initSansSecret_estRefuse() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/init"))
                .andExpect(status().isForbidden());

        verify(firstAdminService, never()).initFirstAdmin();
    }

    @Test
    void initAvecSecretInvalide_estRefuse() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/init")
                        .header("X-Bootstrap-Secret", "mauvaise-valeur"))
                .andExpect(status().isForbidden());

        verify(firstAdminService, never()).initFirstAdmin();
    }

    @Test
    void initAvecBonSecret_lanceLeBootstrap() throws Exception {
        when(firstAdminService.initFirstAdmin()).thenReturn(Map.of("message", "ok"));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/init")
                        .header("X-Bootstrap-Secret", SECRET))
                .andExpect(status().isOk());

        verify(firstAdminService).initFirstAdmin();
    }

    @Test
    void loginBootstrapSansSecret_estRefuse() throws Exception {
        when(firstAdminService.isInitialized()).thenReturn(false);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nomUtilisateur\":\"admin\",\"motDePasse\":\"admin\"}"))
                .andExpect(status().isForbidden());

        verify(firstAdminService, never()).initFirstAdmin();
    }

    @Test
    void loginBootstrapAvecBonSecret_creerLeAdmin() throws Exception {
        when(firstAdminService.isInitialized()).thenReturn(false);
        when(firstAdminService.initFirstAdmin()).thenReturn(Map.of("message", "ok"));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/login")
                        .header("X-Bootstrap-Secret", SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nomUtilisateur\":\"admin\",\"motDePasse\":\"admin\"}"))
                .andExpect(status().isOk());

        verify(firstAdminService).initFirstAdmin();
    }
}
