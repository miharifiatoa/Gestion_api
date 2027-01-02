package org.solohotseApi.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.service.AdminRepriseService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Optional;
import java.util.Set;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * F-21 : la route de reprise vit désormais à {@code POST /api/admin/reprise/apercu}
 * (au lieu du chemin doublé sous /api/acteurs/api/admin/...). Garde de permission
 * identique : MEDIA_PUBLIER (ou ALL) requise.
 */
@WebMvcTest(controllers = AdminRepriseController.class)
class AdminRepriseControllerTest extends BaseWebSecurityTest {

    @MockBean private AdminRepriseService repriseService;

    @BeforeEach
    void stubActeurs() {
        RoleActeur roleStaff = new RoleActeur();
        roleStaff.setCode("STAFF");
        roleStaff.setPermissions(Set.of(RoleActeur.Permission.ALL));   // ALL satisfait hasAnyAuthority('MEDIA_PUBLIER','ALL')
        org.solohotseApi.entity.Acteur staff = new org.solohotseApi.entity.Acteur();
        staff.setIdActeur(1L);
        staff.setActif(true);
        staff.setRole(roleStaff);
        when(acteurRepository.findByIdWithRoleAndPersonne(1L)).thenReturn(Optional.of(staff));

        RoleActeur roleClient = new RoleActeur();
        roleClient.setCode("CLIENT");
        roleClient.setPermissions(Set.of(RoleActeur.Permission.MEDIA_READ));
        org.solohotseApi.entity.Acteur client = new org.solohotseApi.entity.Acteur();
        client.setIdActeur(2L);
        client.setActif(true);
        client.setRole(roleClient);
        when(acteurRepository.findByIdWithRoleAndPersonne(2L)).thenReturn(Optional.of(client));
    }

    @Test
    void routeCorrigee_staffMediaPublier_enfileLesApercus() throws Exception {
        when(repriseService.enqueueApercuPourPhotosSansApercu()).thenReturn(5);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/reprise/apercu")
                        .header("Authorization", bearerStaff("STAFF", Set.of("MEDIA_PUBLIER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photosEnfilees").value(5));

        verify(repriseService).enqueueApercuPourPhotosSansApercu();
    }

    @Test
    void clientRefuse_parLaGardeDePermission() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/reprise/apercu")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isForbidden());
    }
}
