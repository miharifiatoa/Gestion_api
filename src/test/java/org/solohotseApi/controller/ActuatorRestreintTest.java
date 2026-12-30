package org.solohotseApi.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.*;
import org.solohotseApi.security.ScopeService;
import org.solohotseApi.service.MediaSearchService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Optional;
import java.util.Set;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Actuator reste restreint : il n'est pas dans les dépendances de production
 * et, de toute façon, la règle par défaut {@code anyRequest} (STAFF_ONLY)
 * refuse les anonymes comme les clients. Si un jour spring-boot-starter-actuator
 * est ajouté, ce test garantit qu'aucun endpoint ne devient public.
 */
@WebMvcTest(controllers = SearchController.class)
class ActuatorRestreintTest extends BaseWebSecurityTest {

    @MockBean private ProgrammeRepository programmeRepo;
    @MockBean private ActiviteRepository activiteRepo;
    @MockBean private AttributDefinitionRepository attributRepo;
    @MockBean private ValeurAttributRepository valeurRepo;
    @MockBean private NiveauLocalisationRepository niveauRepo;
    @MockBean private LocalisationRepository localisationRepo;
    @MockBean private GroupementRepository groupementRepo;
    @MockBean private BeneficiaireRepository beneficiaireRepo;
    @MockBean private MediaSearchService mediaSearchService;
    @MockBean private ScopeService scopeService;

    @BeforeEach
    void stubActeurs() {
        RoleActeur roleStaff = new RoleActeur();
        roleStaff.setCode("STAFF");
        roleStaff.setDesignationRole("Staff");
        roleStaff.setPermissions(Set.of(RoleActeur.Permission.ALL));
        org.solohotseApi.entity.Acteur staff = new org.solohotseApi.entity.Acteur();
        staff.setIdActeur(1L);
        staff.setActif(true);
        staff.setRole(roleStaff);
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
    void actuator_anonyme_estRefuse() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/actuator/health"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void actuator_client_estRefuse() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/actuator/health")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isForbidden());
    }

    @Test
    void actuator_env_anonyme_estRefuse() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/actuator/env"))
                .andExpect(status().isUnauthorized());
    }
}
