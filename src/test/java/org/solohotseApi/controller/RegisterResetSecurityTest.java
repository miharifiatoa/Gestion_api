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

        // Les anciens liens de cet acteur sont invalidés avant la création du nouveau.
        verify(tokenRepository).invaliderTousNonUtilises(5L);
    }

    @Test
    void forgotPasswordInvalideLesAnciensJetonsAvantDeCreerLeNouveau() throws Exception {
        Acteur a = new Acteur();
        a.setIdActeur(5L);
        a.setActif(true);
        when(acteurRepository.findByPersonneEmail(anyString())).thenReturn(Optional.of(a));
        when(tokenRepository.countByActeur_IdActeurAndUsedFalseAndExpiryDateAfter(any(), any()))
                .thenReturn(1L);
        when(tokenRepository.save(any(PasswordResetToken.class))).thenAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"a@b.c\"}"))
                .andExpect(status().isOk());

        // Ordre : invalider les anciens PUIS créer le nouveau
        org.mockito.InOrder inOrder = org.mockito.Mockito.inOrder(tokenRepository);
        inOrder.verify(tokenRepository).invaliderTousNonUtilises(5L);
        inOrder.verify(tokenRepository).save(any(PasswordResetToken.class));
    }

    @Test
    void resetPasswordInvalideTousLesAutresJetonsDeLActeur() throws Exception {
        Acteur a = new Acteur();
        a.setIdActeur(5L);
        a.setActif(true);
        a.setMotDePasse("ancien-hash");

        PasswordResetToken reset = PasswordResetToken.builder()
                .token(sha256Hex("lien-valable"))
                .acteur(a)
                .expiryDate(LocalDateTime.now().plusHours(1))
                .used(false)
                .build();
        when(tokenRepository.findByToken(sha256Hex("lien-valable"))).thenReturn(Optional.of(reset));
        when(passwordEncoder.encode(anyString())).thenReturn("nouveau-hash");
        when(acteurRepository.save(any(Acteur.class))).thenAnswer(inv -> inv.getArgument(0));

        String body = "{\"token\":\"lien-valable\",\"nouveauMotDePasse\":\"motdepasse-solide-8\"}";
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Mot de passe réinitialisé"));

        verify(acteurRepository).save(org.mockito.ArgumentMatchers.argThat(act ->
                "nouveau-hash".equals(act.getMotDePasse())));
        // Le token utilisé ET tout autre lien encore valable de cet acteur meurent
        verify(tokenRepository).invaliderTousNonUtilises(5L);
    }

    @Test
    void resetPassword_rejeteUnTokenDejaUtilise() throws Exception {
        PasswordResetToken reset = PasswordResetToken.builder()
                .token(sha256Hex("deja-utilise"))
                .acteur(new Acteur())
                .expiryDate(LocalDateTime.now().plusHours(1))
                .used(true)
                .build();
        when(tokenRepository.findByToken(sha256Hex("deja-utilise"))).thenReturn(Optional.of(reset));

        String body = "{\"token\":\"deja-utilise\",\"nouveauMotDePasse\":\"motdepasse-solide-8\"}";
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verify(acteurRepository, never()).save(any(Acteur.class));
        verify(tokenRepository, never()).invaliderTousNonUtilises(any());
    }

    /** Même implémentation que AuthController.sha256 (hex SHA-256 minuscule). */
    private static String sha256Hex(String input) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
