package org.solohotseApi.controller;

import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.PasswordResetToken;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.*;
import org.solohotseApi.security.AuthResponseFactory;
import org.solohotseApi.service.AccesService;
import org.solohotseApi.service.FirstAdminService;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Sécurité de l'inscription et du reset password :
 * - register utilise un DTO (RegisterRequest), pas l'entité Acteur brute
 *   (protection contre l'assignation massive) ;
 * - forgot-password est limitée (max 3 demandes valides par heure).
 */
@WebMvcTest(controllers = AuthController.class)
@TestPropertySource(properties = "app.reset.max-requests-per-hour=3")
class RegisterResetSecurityTest extends BaseWebSecurityTest {

    @MockBean private ActeurAccesRepository acteurAccesRepository;
    @MockBean private RoleActeurRepository roleActeurRepository;
    @MockBean private PasswordResetTokenRepository tokenRepository;
    @MockBean private PasswordEncoder passwordEncoder;
    @MockBean private FirstAdminService firstAdminService;
    @MockBean private AuthResponseFactory authFactory;
    @MockBean private ApplicationEventPublisher events;
    @MockBean private AccesService accesService;

    private RoleActeur roleStaff() {
        RoleActeur r = new RoleActeur();
        r.setIdRoleActeur(7L);
        r.setCode("STAFF");
        r.setDesignationRole("Staff");
        return r;
    }

    @Test
    void registerRejetteUnCorpsActeurBrut() throws Exception {
        // Même si le corps contient un idActeur ou actif, le contrôleur ne doit pas
        // les accepter : il construit l'acteur explicitement via RegisterRequest.
        when(firstAdminService.isInitialized()).thenReturn(true);
        when(acteurRepository.existsByNomUtilisateur(anyString())).thenReturn(false);
        when(roleActeurRepository.findById(7L)).thenReturn(Optional.of(roleStaff()));
        when(passwordEncoder.encode(anyString())).thenReturn("hash-encoded");
        when(acteurRepository.save(any(Acteur.class))).thenAnswer(inv -> inv.getArgument(0));

        String body = "{\"nomUtilisateur\":\"nouveau\",\"motDePasse\":\"secret123\",\"idRoleActeur\":7,\"idPersonne\":null}";
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        // L'acteur sauvé doit être actif et sans id forcé (pas d'assignation massive).
        verify(acteurRepository).save(org.mockito.ArgumentMatchers.argThat(a ->
                a.getIdActeur() == null
                        && Boolean.TRUE.equals(a.getActif())
                        && a.getRole() != null
                        && "STAFF".equals(a.getRole().getCode())
                        && a.getMotDePasse() != null));
    }

    @Test
    void registerRejetteMotDePasseTropCourt() throws Exception {
        when(firstAdminService.isInitialized()).thenReturn(true);
        String body = "{\"nomUtilisateur\":\"nouveau\",\"motDePasse\":\"court\",\"idRoleActeur\":7,\"idPersonne\":null}";
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        verify(acteurRepository, never()).save(any(Acteur.class));
    }

    @Test
    void forgotPasswordRefuseQuandTropDeDemandesRecentes() throws Exception {
        Acteur a = new Acteur();
        a.setIdActeur(5L);
        a.setActif(true);
        when(acteurRepository.findByPersonneEmail(anyString())).thenReturn(Optional.of(a));
        // 3 tokens valides dans la dernière heure → limite atteinte
        when(tokenRepository.countByActeur_IdActeurAndUsedFalseAndExpiryDateAfter(any(), any()))
                .thenReturn(3L);

        String body = "{\"email\":\"a@b.c\"}";
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());

        // Aucun nouveau token ni email ne doit être créé.
        verify(tokenRepository, never()).save(any(PasswordResetToken.class));
        verify(events, never()).publishEvent(any());
    }

    @Test
    void forgotPasswordAccepteSousLaLimite() throws Exception {
        Acteur a = new Acteur();
        a.setIdActeur(5L);
        a.setActif(true);
        when(acteurRepository.findByPersonneEmail(anyString())).thenReturn(Optional.of(a));
        when(tokenRepository.countByActeur_IdActeurAndUsedFalseAndExpiryDateAfter(any(), any()))
                .thenReturn(1L);
        when(tokenRepository.save(any(PasswordResetToken.class))).thenAnswer(inv -> inv.getArgument(0));

        String body = "{\"email\":\"a@b.c\"}";
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        // Un nouveau token non utilisé doit être créé (preuve qu'on n'a pas refusé).
        ArgumentCaptor<PasswordResetToken> captor = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(tokenRepository).save(captor.capture());
        PasswordResetToken saved = captor.getValue();
        org.assertj.core.api.Assertions.assertThat(saved.getToken()).isNotBlank();
        org.assertj.core.api.Assertions.assertThat(saved.getUsed()).isFalse();
    }
}
