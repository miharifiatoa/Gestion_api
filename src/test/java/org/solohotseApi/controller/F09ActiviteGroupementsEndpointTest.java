package org.solohotseApi.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.entity.Activite;
import org.solohotseApi.entity.Groupement;
import org.solohotseApi.repository.ActiviteRepository;
import org.solohotseApi.repository.AttributDefinitionRepository;
import org.solohotseApi.repository.GroupementRepository;
import org.solohotseApi.repository.ProgrammeRepository;
import org.solohotseApi.security.ScopeService;
import org.solohotseApi.service.ActiviteService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * F-09 : POST /api/activites/{id}/groupements — rattache des groupements à
 * une activité (union) ; activité ou groupement inconnu → 4xx {message}.
 */
@WebMvcTest(controllers = ActiviteController.class)
class F09ActiviteGroupementsEndpointTest extends BaseWebSecurityTest {

    @MockBean private ProgrammeRepository programmeRepository;
    @MockBean private ActiviteRepository activiteRepository;
    @MockBean private ActiviteService service;
    @MockBean private GroupementRepository groupementRepository;
    @MockBean private AttributDefinitionRepository attributDefinitionRepository;
    @MockBean private ScopeService scopeService;

    @BeforeEach
    void stubActeurs() {
        // Phase 4 : @PreAuthorize explicite → le rôle EN BASE doit porter
        // ACTIVITE_WRITE (les autorités du filtre viennent du rôle en base).
        stubActeurActif(1L, "STAFF", org.solohotseApi.entity.RoleActeur.Permission.ACTIVITE_WRITE);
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

    private Activite activite() {
        Activite a = new Activite();
        a.setIdActivite(5L);
        a.setGroupements(new HashSet<>());
        return a;
    }

    @Test
    void staff_rattacheLesGroupementsALActivite() throws Exception {
        Activite a = activite();
        when(activiteRepository.findById(5L)).thenReturn(Optional.of(a));
        Groupement g10 = new Groupement(); g10.setIdGroupement(10L);
        Groupement g11 = new Groupement(); g11.setIdGroupement(11L);
        when(groupementRepository.findAllById(List.of(10L, 11L))).thenReturn(List.of(g10, g11));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/activites/5/groupements")
                        .header("Authorization", bearerStaff("STAFF", Set.of("ACTIVITE_WRITE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupements\":[10,11]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groupements[0]").value(10))
                .andExpect(jsonPath("$.groupements[1]").value(11));

        verify(activiteRepository).save(a);
    }

    @Test
    void activiteInconnue_repond404() throws Exception {
        when(activiteRepository.findById(99L)).thenReturn(Optional.empty());

        mockMvc.perform(MockMvcRequestBuilders.post("/api/activites/99/groupements")
                        .header("Authorization", bearerStaff("STAFF", Set.of("ACTIVITE_WRITE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupements\":[10]}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Activité introuvable"));
    }

    @Test
    void groupementInconnu_repond400AvecMessage() throws Exception {
        Activite a = activite();
        when(activiteRepository.findById(5L)).thenReturn(Optional.of(a));
        when(groupementRepository.findAllById(any())).thenReturn(List.of());

        mockMvc.perform(MockMvcRequestBuilders.post("/api/activites/5/groupements")
                        .header("Authorization", bearerStaff("STAFF", Set.of("ACTIVITE_WRITE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupements\":[777]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Un ou plusieurs groupements sont introuvables"));
    }

    @Test
    void client_repond403ParLaRegleUrl() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/api/activites/5/groupements")
                        .header("Authorization", bearerClient())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupements\":[10]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void staffSansActiviteWrite_repond403() throws Exception {
        // Phase 4 : permission d'écriture explicite — un staff sans ACTIVITE_WRITE
        // est refusé même si la règle URL STAFF_ONLY le laisse passer.
        stubActeurActif(1L, "STAFF", org.solohotseApi.entity.RoleActeur.Permission.MEDIA_READ);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/activites/5/groupements")
                        .header("Authorization", bearerStaff("STAFF", java.util.Set.of("MEDIA_READ")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupements\":[10]}"))
                .andExpect(status().isForbidden());

        verify(activiteRepository, never()).findById(any());
    }

    @Test
    void groupementHorsPerimetre_repond403EtNeSauvegardePas() throws Exception {
        // Phase 4 : contrôle du périmètre de CHAQUE groupement ajouté.
        Activite a = activite();
        when(activiteRepository.findById(5L)).thenReturn(Optional.of(a));
        Groupement g10 = new Groupement(); g10.setIdGroupement(10L);
        when(groupementRepository.findAllById(List.of(10L))).thenReturn(List.of(g10));
        doThrow(new org.springframework.security.access.AccessDeniedException(
                        "Groupement hors de votre périmètre (id 10)"))
                .when(scopeService).requireGroupement(10L);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/activites/5/groupements")
                        .header("Authorization", bearerStaff("STAFF", java.util.Set.of("ACTIVITE_WRITE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupements\":[10]}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Accès refusé"));

        verify(activiteRepository, never()).save(any());
    }
}
