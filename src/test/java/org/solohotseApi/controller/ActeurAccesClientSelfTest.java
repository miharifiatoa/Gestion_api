package org.solohotseApi.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.service.AccesService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Un acteur — y compris CLIENT — peut consulter SON propre périmètre
 * ({@code GET /api/acteurs/{id}/acces}, {@code .../role}, {@code .../effectif})
 * via {@code @accesGuard.isSelf}, mais ne peut ni consulter celui d'un autre
 * ni écrire. Les règles HTTP doivent être évaluées AVANT la règle générique
 * {@code GET /api/acteurs/**} (STAFF_ONLY) sans quoi le self-access est
 * masqué.
 */
@WebMvcTest(controllers = ActeurAccesController.class)
class ActeurAccesClientSelfTest extends BaseWebSecurityTest {

    @MockBean private AccesService service;

    @BeforeEach
    void stubActeurs() {
        RoleActeur roleClient = new RoleActeur();
        roleClient.setCode("CLIENT");
        roleClient.setDesignationRole("Client");
        roleClient.setPermissions(Set.of(RoleActeur.Permission.MEDIA_READ));

        org.solohotseApi.entity.Acteur client = new org.solohotseApi.entity.Acteur();
        client.setIdActeur(2L);
        client.setActif(true);
        client.setRole(roleClient);
        when(acteurRepository.findByIdWithRoleAndPersonne(2L)).thenReturn(Optional.of(client));

        RoleActeur roleStaff = new RoleActeur();
        roleStaff.setCode("STAFF");
        roleStaff.setDesignationRole("Staff");
        roleStaff.setPermissions(Set.of(RoleActeur.Permission.ACTEUR_READ, RoleActeur.Permission.ALL));

        org.solohotseApi.entity.Acteur staff = new org.solohotseApi.entity.Acteur();
        staff.setIdActeur(1L);
        staff.setActif(true);
        staff.setRole(roleStaff);
        when(acteurRepository.findByIdWithRoleAndPersonne(1L)).thenReturn(Optional.of(staff));

        when(service.listActeurAcces(2L)).thenReturn(List.of());
        when(service.listRoleAcces(2L)).thenReturn(List.of());
        when(service.listActeurAcces(3L)).thenReturn(List.of());
    }

    @Test
    void clientConsulteSonProprePerimetre_repond200() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/acteurs/2/acces")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isOk());
    }

    @Test
    void clientConsulteLePerimetreDeSonRole_repond200() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/acteurs/2/acces/role")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isOk());
    }

    @Test
    void clientConsulteLEffectifDeSonPropreCompte_repond200() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/acteurs/2/acces/effectif")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isOk());
    }

    @Test
    void clientConsulteUnAutreActeur_repond403() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/acteurs/3/acces")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isForbidden());
    }

    @Test
    void staffAvecActeurReadConsulteUnAutreActeur_repond200() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/acteurs/3/acces")
                        .header("Authorization",
                                "Bearer " + jwt.generateToken(1L, "staff", "Staff", "STAFF",
                                        Set.of(RoleActeur.Permission.ACTEUR_READ))))
                .andExpect(status().isOk());
    }

    @Test
    void clientEcritLePerimetre_repond403() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.put("/api/acteurs/2/acces")
                        .header("Authorization", bearerClient())
                        .contentType("application/json")
                        .content("[]"))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonyme_estRefuse() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/acteurs/2/acces"))
                .andExpect(status().isUnauthorized());
    }
}
