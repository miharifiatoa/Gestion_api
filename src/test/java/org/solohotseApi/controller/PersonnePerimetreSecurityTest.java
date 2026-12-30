package org.solohotseApi.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.entity.Beneficiaire;
import org.solohotseApi.entity.Personne;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.BeneficiaireRepository;
import org.solohotseApi.security.Scope;
import org.solohotseApi.security.ScopeService;
import org.solohotseApi.service.PersonneService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Garde-fous de périmètre de {@code PersonneController} : les personnes
 * rattachées à un bénéficiaire hors du périmètre d'un staff non global sont
 * masquées (liste) et refusées (lecture / modification / suppression par id).
 * Les personnes sans bénéficiaire (acteurs) restent visibles au staff,
 * comme via /api/acteurs.
 */
@WebMvcTest(controllers = PersonneController.class)
class PersonnePerimetreSecurityTest extends BaseWebSecurityTest {

    @MockBean private PersonneService service;
    @MockBean private ScopeService scope;
    @MockBean private BeneficiaireRepository beneficiaireRepository;

    private Personne p1; // bénéficiaire 100 (dans le périmètre)
    private Personne p2; // bénéficiaire 200 (hors périmètre)
    private Personne p3; // sans bénéficiaire

    @BeforeEach
    void stubStaffActorEtPersonnes() {
        RoleActeur role = new RoleActeur();
        role.setCode("STAFF");
        role.setDesignationRole("Staff");
        role.setPermissions(Set.of(RoleActeur.Permission.ALL));
        org.solohotseApi.entity.Acteur staff = new org.solohotseApi.entity.Acteur();
        staff.setIdActeur(1L);
        staff.setActif(true);
        staff.setRole(role);
        when(acteurRepository.findByIdWithRoleAndPersonne(1L)).thenReturn(Optional.of(staff));

        p1 = new Personne();
        p1.setIdPersonne(1L);
        p1.setNomComplet("Rakoto In Scope");
        p2 = new Personne();
        p2.setIdPersonne(2L);
        p2.setNomComplet("Rabe Hors Scope");
        p3 = new Personne();
        p3.setIdPersonne(3L);
        p3.setNomComplet("Rasoa Actrice");

        Beneficiaire b1 = new Beneficiaire();
        b1.setIdBeneficiaire(100L);
        Beneficiaire b2 = new Beneficiaire();
        b2.setIdBeneficiaire(200L);

        // Périmètre : bénéficiaire 100 uniquement
        when(scope.get()).thenReturn(new Scope(false,
                Set.of(), Set.of(), Set.of(), Set.of(), Set.of(), Set.of(100L), Set.of()));

        when(beneficiaireRepository.findByPersonne_IdPersonne(1L)).thenReturn(Optional.of(b1));
        when(beneficiaireRepository.findByPersonne_IdPersonne(2L)).thenReturn(Optional.of(b2));
        when(beneficiaireRepository.findByPersonne_IdPersonne(3L)).thenReturn(Optional.empty());
    }

    @Test
    void getAll_masqueLesPersonnesDesBeneficiairesHorsPerimetre() throws Exception {
        when(service.getAll()).thenReturn(List.of(p1, p2, p3));
        when(beneficiaireRepository.findPersonneIdBeneficiaireIdPairs(any()))
                .thenReturn(List.<Object[]>of(new Object[]{1L, 100L}, new Object[]{2L, 200L}));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/personnes")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].idPersonne").value(1))
                .andExpect(jsonPath("$[1].idPersonne").value(3));
    }

    @Test
    void getById_personneDuPerimetre_repond200() throws Exception {
        when(service.getById(1L)).thenReturn(p1);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/personnes/1")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idPersonne").value(1));
    }

    @Test
    void getById_personneHorsPerimetre_repond403() throws Exception {
        when(service.getById(2L)).thenReturn(p2);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/personnes/2")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Accès refusé"));
    }

    @Test
    void getById_personneSansBeneficiaire_repond200() throws Exception {
        when(service.getById(3L)).thenReturn(p3);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/personnes/3")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isOk());
    }

    @Test
    void getById_staffGlobal_passeSansVerifBeneficiaire() throws Exception {
        when(scope.get()).thenReturn(Scope.all());
        when(service.getById(2L)).thenReturn(p2);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/personnes/2")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isOk());

        verify(beneficiaireRepository, never()).findByPersonne_IdPersonne(anyLong());
    }

    @Test
    void update_personneHorsPerimetre_repond403EtNeModifiePas() throws Exception {
        when(service.getById(2L)).thenReturn(p2);

        mockMvc.perform(MockMvcRequestBuilders.put("/api/personnes/2")
                        .header("Authorization", bearerStaff())
                        .contentType("application/json")
                        .content("{\"nomComplet\":\"Pirate\"}"))
                .andExpect(status().isForbidden());

        verify(service, never()).update(anyLong(), any());
    }

    @Test
    void delete_personneHorsPerimetre_repond403EtNeSupprimePas() throws Exception {
        when(service.getById(2L)).thenReturn(p2);

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/personnes/2")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isForbidden());

        verify(service, never()).delete(anyLong());
    }

    @Test
    void delete_personneDuPerimetre_repond204() throws Exception {
        when(service.getById(1L)).thenReturn(p1);

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/personnes/1")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isNoContent());

        verify(service).delete(1L);
    }
}
