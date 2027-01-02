package org.solohotseApi.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.repository.ActeurAccesRepository;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * F-09 : GET /api/acteurs/acces/cibles/{type}/{id}/acteurs — le sens inverse
 * des cibles d'un acteur ; type inconnu → 400 ; client → 403 (règle URL staff).
 */
@WebMvcTest(controllers = ActeurCiblesController.class)
class F09ActeurCiblesEndpointTest extends BaseWebSecurityTest {

    @MockBean private ActeurAccesRepository acteurAccesRepository;

    @BeforeEach
    void stubActeurs() {
        stubActeurActif(1L, "STAFF", org.solohotseApi.entity.RoleActeur.Permission.ACTEUR_READ);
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
    void staffActeurRead_listeLesActeursDeLaCible() throws Exception {
        when(acteurAccesRepository.findActeurIdsByTypeAccesAndIdCible(
                eq(org.solohotseApi.entity.ActeurAcces.TypeAcces.PROGRAMME), eq(7L)))
                .thenReturn(List.of(1L, 5L));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/acteurs/acces/cibles/PROGRAMME/7/acteurs")
                        .header("Authorization",
                                bearerStaff("STAFF", java.util.Set.of("ACTEUR_READ"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acteurIds[0]").value(1))
                .andExpect(jsonPath("$.acteurIds[1]").value(5));
    }

    @Test
    void typeInconnu_repond400AvecMessage() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/acteurs/acces/cibles/ZZZ/7/acteurs")
                        .header("Authorization",
                                bearerStaff("STAFF", java.util.Set.of("ACTEUR_READ"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "Type de cible invalide : ZZZ (PROGRAMME, LOCALISATION, GROUPEMENT, NIVEAU, ACTIVITE)"));
    }

    @Test
    void client_repond403ParLaRegleUrl() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/acteurs/acces/cibles/PROGRAMME/7/acteurs")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isForbidden());
    }
}
