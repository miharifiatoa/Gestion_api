package org.solohotseApi.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.service.AccesService;
import org.solohotseApi.service.ActeurService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrat d'erreur de la suppression d'acteur : dernier admin-sys → 409,
 * acteur introuvable → 404, toujours {"message"} — jamais un 500.
 */
@WebMvcTest(controllers = ActeurController.class)
class ActeurControllerDeleteRefusTest extends BaseWebSecurityTest {

    @MockBean private ActeurService service;
    @MockBean private AccesService accesService;
    @MockBean private org.solohotseApi.security.ScopeService scopeService;

    @BeforeEach
    void stubStaff() {
        RoleActeur role = new RoleActeur();
        role.setCode("STAFF");
        role.setDesignationRole("Staff");
        role.setPermissions(Set.of(RoleActeur.Permission.ALL));
        org.solohotseApi.entity.Acteur staff = new org.solohotseApi.entity.Acteur();
        staff.setIdActeur(1L);
        staff.setActif(true);
        staff.setRole(role);
        when(acteurRepository.findByIdWithRoleAndPersonne(1L)).thenReturn(Optional.of(staff));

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
    void delete_dernierAdminSys_repond409AvecMessage() throws Exception {
        doThrow(new IllegalStateException(
                "Impossible de supprimer le dernier admin-sys : créez d'abord un autre admin-sys"))
                .when(service).delete(eq(7L));

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/acteurs/7")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Impossible de supprimer le dernier admin-sys : créez d'abord un autre admin-sys"));
    }

    @Test
    void delete_acteurIntrouvable_repond404AvecMessage() throws Exception {
        doThrow(new ResponseStatusException(NOT_FOUND, "Acteur introuvable"))
                .when(service).delete(eq(404L));

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/acteurs/404")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Acteur introuvable"));
    }

    @Test
    void delete_sansActeurWrite_repond403() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/acteurs/7")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isForbidden());
    }

    @Test
    void delete_anonyme_repond401() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/acteurs/7"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void delete_soiMeme_repond409EtNAppellePasLeService() throws Exception {
        // bearerStaff = acteur #1 : supprimer /api/acteurs/1 est refusé (F-24)
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/acteurs/1")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Vous ne pouvez pas supprimer votre propre compte"));
        verify(service, never()).delete(1L);
    }
}
