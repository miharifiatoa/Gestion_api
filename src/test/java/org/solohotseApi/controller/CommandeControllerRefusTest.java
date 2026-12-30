package org.solohotseApi.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.entity.Commande;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.JournalAuditRepository;
import org.solohotseApi.service.CommandeService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrat d'erreur du checkout : un refus métier (panier vide, média non
 * vendable, consentement, licence…) renvoie 4xx avec {"message"} — jamais le
 * 500 générique — et un staff peut toujours confirmer un paiement.
 */
@WebMvcTest(controllers = CommandeController.class)
class CommandeControllerRefusTest extends BaseWebSecurityTest {

    @MockBean private CommandeService commandeService;
    @MockBean private JournalAuditRepository auditRepo;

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
        roleStaff.setPermissions(Set.of(RoleActeur.Permission.ALL));
        org.solohotseApi.entity.Acteur staff = new org.solohotseApi.entity.Acteur();
        staff.setIdActeur(1L);
        staff.setActif(true);
        staff.setRole(roleStaff);
        when(acteurRepository.findByIdWithRoleAndPersonne(1L)).thenReturn(Optional.of(staff));
    }

    @Test
    void passer_panierVide_repond409AvecMessage() throws Exception {
        when(commandeService.passer()).thenThrow(new IllegalStateException("Panier vide"));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/commandes")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Panier vide"));
    }

    @Test
    void passer_licenceInconnue_repond400AvecMessage() throws Exception {
        when(commandeService.passer()).thenThrow(new IllegalArgumentException("Licence inconnue : XX"));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/commandes")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Licence inconnue : XX"));
    }

    @Test
    void passer_ok_repond200() throws Exception {
        Commande c = Commande.builder()
                .idCommande(100L).acteur("2").statut("EN_ATTENTE_PAIEMENT")
                .total(new BigDecimal("18.00")).devise("EUR")
                .build();
        when(commandeService.passer()).thenReturn(c);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/commandes")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idCommande").value(100))
                .andExpect(jsonPath("$.total").value(18.00))
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE_PAIEMENT"));
    }

    @Test
    void confirmer_commandeInconnue_repond404AvecMessage() throws Exception {
        when(commandeService.confirmerPaiement(404L, "REF"))
                .thenThrow(new IllegalArgumentException("Commande introuvable"));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/commandes/404/paiement")
                        .header("Authorization", bearerStaff())
                        .contentType("application/json")
                        .content("{\"reference\":\"REF\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Commande introuvable"));
    }

    @Test
    void confirmer_sansPermissionPaiement_repond403() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/api/commandes/10/paiement")
                        .header("Authorization", bearerClient())
                        .contentType("application/json")
                        .content("{\"reference\":\"REF\"}"))
                .andExpect(status().isForbidden());
    }
}
