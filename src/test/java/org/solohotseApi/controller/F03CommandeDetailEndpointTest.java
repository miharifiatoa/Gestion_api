package org.solohotseApi.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.entity.Commande;
import org.solohotseApi.service.CommandeService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * F-03 : détail d'une commande — le propriétaire y accède, un autre acteur
 * reçoit 404 (anti-énumération), le staff à COMMANDE_READ voit tout.
 */
@WebMvcTest(controllers = CommandeController.class)
class F03CommandeDetailEndpointTest extends BaseWebSecurityTest {

    @MockBean private CommandeService commandeService;

    @BeforeEach
    void stubActeurs() {
        stubActeurActif(1L, "STAFF", org.solohotseApi.entity.RoleActeur.Permission.COMMANDE_READ);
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
    void proprietaire_litSaCommande() throws Exception {
        Commande c = new Commande();
        when(commandeService.chercher(eq(5L), eq(2L), eq(false))).thenReturn(Optional.of(c));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/commandes/5")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isOk());
    }

    @Test
    void autreActeur_repond404AntiEnumeration() throws Exception {
        when(commandeService.chercher(eq(5L), eq(2L), eq(false))).thenReturn(Optional.empty());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/commandes/5")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Commande introuvable"));
    }

    @Test
    void staffACommandeRead_litTouteCommande() throws Exception {
        when(commandeService.chercher(eq(5L), eq(1L), eq(true)))
                .thenReturn(Optional.of(new Commande()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/commandes/5")
                        .header("Authorization",
                                bearerStaff("STAFF", java.util.Set.of("COMMANDE_READ"))))
                .andExpect(status().isOk());

        verify(commandeService).chercher(eq(5L), eq(1L), eq(true));
    }
}
