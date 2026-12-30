package org.solohotseApi.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.CommandeLigneRepository;
import org.solohotseApi.repository.LicenceRepository;
import org.solohotseApi.service.MediaService;
import org.solohotseApi.service.TelechargementQuotaService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrat du téléchargement : quota dépassé → 429 {"message"} ; achat requis →
 * 403 ; accès nominal → 200 avec l'URL signée et son expiration.
 */
@WebMvcTest(controllers = TelechargementController.class)
class TelechargementQuotaWebTest extends BaseWebSecurityTest {

    @MockBean private CommandeLigneRepository lignes;
    @MockBean private LicenceRepository licences;
    @MockBean private MediaService media;
    @MockBean private TelechargementQuotaService quota;

    @BeforeEach
    void stubClient() {
        RoleActeur roleClient = new RoleActeur();
        roleClient.setCode("CLIENT");
        roleClient.setDesignationRole("Client");
        roleClient.setPermissions(Set.of(RoleActeur.Permission.MEDIA_READ));
        org.solohotseApi.entity.Acteur client = new org.solohotseApi.entity.Acteur();
        client.setIdActeur(2L);
        client.setActif(true);
        client.setRole(roleClient);
        when(acteurRepository.findByIdWithRoleAndPersonne(2L)).thenReturn(Optional.of(client));
    }

    @Test
    void quotaDepasse_repond429AvecMessage() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Quota de téléchargements atteint (60 par heure). Réessayez plus tard."))
                .when(quota).verifierEtReserver(eq(2L));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/telechargements/5")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message")
                        .value("Quota de téléchargements atteint (60 par heure). Réessayez plus tard."));
    }

    @Test
    void achatRequis_repond403() throws Exception {
        doNothing().when(quota).verifierEtReserver(anyLong());
        when(lignes.licencePayee(eq(2L), eq(5L))).thenReturn(Optional.empty());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/telechargements/5")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isForbidden());
    }

    @Test
    void accesNominal_repond200AvecLien() throws Exception {
        doNothing().when(quota).verifierEtReserver(eq(2L));
        when(lignes.licencePayee(eq(2L), eq(5L))).thenReturn(Optional.of("WEB"));
        org.solohotseApi.entity.Licence web = org.solohotseApi.entity.Licence.builder()
                .code("WEB").libelle("Web").variante("WEB").coefficient(java.math.BigDecimal.ONE)
                .build();
        when(licences.findById("WEB")).thenReturn(Optional.of(web));
        when(media.getSignedDownloadUrl(5L, "WEB")).thenReturn("https://minio/signed");

        mockMvc.perform(MockMvcRequestBuilders.get("/api/telechargements/5")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://minio/signed"))
                .andExpect(jsonPath("$.expireEnSecondes").value(300));
    }

    @Test
    void anonyme_estRefuse() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/telechargements/5"))
                .andExpect(status().isUnauthorized());
    }
}
