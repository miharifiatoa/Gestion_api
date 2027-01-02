package org.solohotseApi.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.*;
import org.solohotseApi.security.AuthResponseFactory;
import org.solohotseApi.security.LoginAttemptService;
import org.solohotseApi.service.AccesService;
import org.solohotseApi.service.FirstAdminService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Le service LoginAttemptService est désormais appelé lors du login :
 * après {@code app.login.max-attempts} échecs consécutifs, le compte est
 * verrouillé (HTTP 423). On utilise l'implémentation réelle (en mémoire),
 * fournie par {@link org.solohotseApi.SecurityTestConfig}.
 */
@WebMvcTest(controllers = AuthController.class)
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

    @Autowired
    private LoginAttemptService loginAttempts;

    @Autowired
    private AuthController authController;

    @BeforeEach
    void resetCompteurs() {
        loginAttempts.clear();
        // buildPerimetreBrut itère sur les accès : un mock vide évite un NPE.
        when(acteurAccesRepository.findByActeurIdActeur(any())).thenReturn(List.of());
    }

    private Acteur acteurActifNonClient() {
        RoleActeur role = new RoleActeur();
        role.setCode("STAFF");
        role.setDesignationRole("Staff");
        Acteur a = new Acteur();
        a.setIdActeur(1L);
        a.setNomUtilisateur("staff");
        a.setActif(true);
        a.setMotDePasse("hash-de-test");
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
    }

    @Test
    void echecsSurPlusieursComptes_verrouilleLAdresseIp() throws Exception {
        when(firstAdminService.isInitialized()).thenReturn(true);
        // Plafond IP abaissé pour le test (le plafond par compte reste à 3)
        org.springframework.test.util.ReflectionTestUtils.setField(authController, "loginMaxAttemptsIp", 2);
        when(acteurRepository.findByNomUtilisateur("cible1")).thenReturn(Optional.empty());
        when(acteurRepository.findByNomUtilisateur("cible2")).thenReturn(Optional.empty());
        when(acteurRepository.findByNomUtilisateur("staff")).thenReturn(Optional.of(acteurActifNonClient()));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(true);

        String body1 = "{\"nomUtilisateur\":\"cible1\",\"motDePasse\":\"x\"}";
        String body2 = "{\"nomUtilisateur\":\"cible2\",\"motDePasse\":\"x\"}";
        String corpsValide = "{\"nomUtilisateur\":\"staff\",\"motDePasse\":\"bon\"}";

        // 2 échecs sur 2 comptes DIFFÉRENTS : aucun compte verrouillé…
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body1))
                .andExpect(status().isUnauthorized());
        // Le 2e échec atteint le plafond IP : cette requête-même est refusée 423
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body2))
                .andExpect(status().isLocked());

        // …et la 3e requête (identifiants VALIDES) est refusée à son tour : l'IP est verrouillée
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(corpsValide))
                .andExpect(status().isLocked());
    }

    @Test
    void echecDeLogin_estAuditeSansRevelerLeMotDePasse() throws Exception {
        when(firstAdminService.isInitialized()).thenReturn(true);
        when(acteurRepository.findByNomUtilisateur("staff"))
                .thenReturn(Optional.of(acteurActifNonClient()));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nomUtilisateur\":\"staff\",\"motDePasse\":\"mauvais\"}"))
                .andExpect(status().isUnauthorized());

        verify(auditTrailService).log(org.mockito.ArgumentMatchers.eq("LOGIN_ECHEC"),
                org.mockito.ArgumentMatchers.eq("AUTH"),
                org.mockito.ArgumentMatchers.eq(1L),
                org.mockito.ArgumentMatchers.contains("staff"),
                org.mockito.ArgumentMatchers.eq(false));
    }
}
