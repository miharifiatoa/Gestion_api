package org.solohotseApi.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.service.ActeurService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * F-09 : PATCH /api/acteurs/{id}/actif — activation/désactivation sans
 * renvoyer l'entité complète ; dernier admin-sys → 409 ; champ manquant → 400.
 */
@WebMvcTest(controllers = ActeurController.class)
class F09ActeurActifPatchTest extends BaseWebSecurityTest {

    @MockBean private ActeurService service;
    @MockBean private org.solohotseApi.service.AccesService accesService;
    @MockBean private org.solohotseApi.security.ScopeService scopeService;

    @BeforeEach
    void stubActeurs() {
        stubActeurActif(1L, "STAFF", org.solohotseApi.entity.RoleActeur.Permission.ACTEUR_WRITE);
        stubActeurActif(2L, "CLIENT");
    }

    private void stubActeurActif(Long id, String roleCode,
                                 org.solohotseApi.entity.RoleActeur.Permission... perms) {
        org.solohotseApi.entity.RoleActeur role = new org.solohotseApi.entity.RoleActeur();
        role.setCode(roleCode);
        role.setPermissions(java.util.Set.of(perms));
        org.solohotseApi.entity.Acteur a = new org.solohotseApi.entity.Acteur();
        a.setIdActeur(id);
        a.setActif(true);
        a.setRole(role);
        when(acteurRepository.findByIdWithRoleAndPersonne(id)).thenReturn(Optional.of(a));
    }

    @Test
    void staffActeurWrite_basculeLEtat() throws Exception {
        when(service.definirActif(eq(3L), eq(false))).thenReturn(null);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/acteurs/3/actif")
                        .header("Authorization",
                                bearerStaff("STAFF", java.util.Set.of("ACTEUR_WRITE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actif\":false}"))
                .andExpect(status().isOk());

        verify(service).definirActif(eq(3L), eq(false));
    }

    @Test
    void champActifManquant_repond400() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.patch("/api/acteurs/3/actif")
                        .header("Authorization",
                                bearerStaff("STAFF", java.util.Set.of("ACTEUR_WRITE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void dernierAdminSys_repond409() throws Exception {
        when(service.definirActif(eq(4L), eq(false)))
                .thenThrow(new IllegalStateException(
                        "Impossible de désactiver le dernier admin-sys : créez d'abord un autre admin-sys"));

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/acteurs/4/actif")
                        .header("Authorization",
                                bearerStaff("STAFF", java.util.Set.of("ACTEUR_WRITE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actif\":false}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(
                        "Impossible de désactiver le dernier admin-sys : créez d'abord un autre admin-sys"));
    }

    @Test
    void client_repond403ParLaRegleUrl() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.patch("/api/acteurs/3/actif")
                        .header("Authorization", bearerClient())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actif\":false}"))
                .andExpect(status().isForbidden());
    }
}
