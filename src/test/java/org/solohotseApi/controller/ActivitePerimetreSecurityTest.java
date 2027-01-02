package org.solohotseApi.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.entity.Activite;
import org.solohotseApi.entity.Groupement;
import org.solohotseApi.entity.Programme;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.ActiviteRepository;
import org.solohotseApi.repository.AttributDefinitionRepository;
import org.solohotseApi.repository.GroupementRepository;
import org.solohotseApi.repository.ProgrammeRepository;
import org.solohotseApi.security.ScopeService;
import org.solohotseApi.service.ActiviteService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Garde-fous de périmètre de {@code ActiviteController} : le contrôleur délègue
 * à {@code ScopeService.require*} — hors périmètre, ce garde-fou lève
 * {@code AccessDeniedException} et la requête doit renvoyer 403 sans toucher
 * aux données. Dans le périmètre, la requête se déroule normalement.
 */
@WebMvcTest(controllers = ActiviteController.class)
class ActivitePerimetreSecurityTest extends BaseWebSecurityTest {

    @MockBean private ProgrammeRepository programmeRepository;
    @MockBean private ActiviteRepository activiteRepository;
    @MockBean private ActiviteService service;
    @MockBean private GroupementRepository groupementRepository;
    @MockBean private AttributDefinitionRepository attributDefinitionRepository;
    @MockBean private ScopeService scope;

    @BeforeEach
    void stubStaffActor() {
        RoleActeur role = new RoleActeur();
        role.setCode("STAFF");
        role.setDesignationRole("Staff");
        role.setPermissions(Set.of(RoleActeur.Permission.ALL));
        org.solohotseApi.entity.Acteur staff = new org.solohotseApi.entity.Acteur();
        staff.setIdActeur(1L);
        staff.setActif(true);
        staff.setRole(role);
        when(acteurRepository.findByIdWithRoleAndPersonne(1L)).thenReturn(Optional.of(staff));
    }

    /** Simule le garde-fou réel : l'activité id est hors du périmètre du staff. */
    private void activiteHorsPerimetre(Long id) {
        doThrow(new AccessDeniedException("Activité hors de votre périmètre (id " + id + ")"))
                .when(scope).requireActivite(id);
    }

    @Test
    void getByIdDansLePerimetre_repond200() throws Exception {
        // requireActivite(7) : le mock ne lève pas => activité du périmètre
        Activite a = new Activite();
        a.setIdActivite(7L);
        a.setNomActivite("Activite autorisee");
        when(service.getById(7L)).thenReturn(a);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/activites/7")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idActivite").value(7));
    }

    @Test
    void getByIdHorsPerimetre_repond403EtNInterrogePasLeService() throws Exception {
        activiteHorsPerimetre(9L);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/activites/9")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Accès refusé"));

        verify(service, never()).getById(anyLong());
    }

    @Test
    void deleteHorsPerimetre_repond403() throws Exception {
        activiteHorsPerimetre(9L);

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/activites/9")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isForbidden());

        verify(service, never()).delete(anyLong());
    }

    @Test
    void deleteDansLePerimetre_repond204() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/activites/7")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isNoContent());

        verify(service).delete(7L);
    }

    @Test
    void updateHorsPerimetre_repond403() throws Exception {
        activiteHorsPerimetre(9L);

        mockMvc.perform(MockMvcRequestBuilders.put("/api/activites/9")
                        .header("Authorization", bearerStaff())
                        .contentType("application/json")
                        .content("{\"nomActivite\":\"X\"}"))
                .andExpect(status().isForbidden());

        verify(activiteRepository, never()).findById(anyLong());
    }

    @Test
    void updateDansLePerimetre_repond200() throws Exception {
        Activite existante = new Activite();
        existante.setIdActivite(7L);
        existante.setNomActivite("Ancien nom");
        when(activiteRepository.findById(7L)).thenReturn(Optional.of(existante));
        when(activiteRepository.save(any(Activite.class))).thenAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(MockMvcRequestBuilders.put("/api/activites/7")
                        .header("Authorization", bearerStaff())
                        .contentType("application/json")
                        .content("{\"nomActivite\":\"Nouveau nom\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nomActivite").value("Nouveau nom"));
    }

    @Test
    void addActiviteSousProgrammeHorsPerimetre_repond403() throws Exception {
        doThrow(new AccessDeniedException("Programme hors de votre périmètre (id 9)"))
                .when(scope).requireProgramme(9L);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/programmes/9/activites")
                        .header("Authorization", bearerStaff())
                        .contentType("application/json")
                        .content("{\"nomActivite\":\"X\",\"groupements\":[{\"idGroupement\":3}]}"))
                .andExpect(status().isForbidden());

        verify(programmeRepository, never()).findById(anyLong());
    }

    @Test
    void addActivite_groupementHorsPerimetre_repond403EtNeSauvegardePas() throws Exception {
        // Phase 4 : même programme du périmètre, un groupement du corps hors
        // périmètre fait refuser la création (résolveGroupements contrôle chaque id).
        Programme p = new Programme();
        p.setIdProgramme(5L);
        when(programmeRepository.findById(5L)).thenReturn(Optional.of(p));

        Groupement g = new Groupement();
        g.setIdGroupement(3L);
        when(groupementRepository.findAllById(any())).thenReturn(List.of(g));
        doThrow(new AccessDeniedException("Groupement hors de votre périmètre (id 3)"))
                .when(scope).requireGroupement(3L);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/programmes/5/activites")
                        .header("Authorization", bearerStaff())
                        .contentType("application/json")
                        .content("{\"nomActivite\":\"X\",\"groupements\":[{\"idGroupement\":3}]}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Accès refusé"));

        verify(activiteRepository, never()).save(any(Activite.class));
    }

    @Test
    void addActiviteSousProgrammeDuPerimetre_repond201() throws Exception {
        Programme p = new Programme();
        p.setIdProgramme(5L);
        when(programmeRepository.findById(5L)).thenReturn(Optional.of(p));

        Groupement g = new Groupement();
        g.setIdGroupement(3L);
        when(groupementRepository.findAllById(any())).thenReturn(List.of(g));
        when(activiteRepository.save(any(Activite.class))).thenAnswer(inv -> {
            Activite a = inv.getArgument(0);
            a.setIdActivite(77L);
            return a;
        });

        mockMvc.perform(MockMvcRequestBuilders.post("/api/programmes/5/activites")
                        .header("Authorization", bearerStaff())
                        .contentType("application/json")
                        .content("{\"nomActivite\":\"Nouvelle activite\",\"groupements\":[{\"idGroupement\":3}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idActivite").value(77));
    }

    @Test
    void getAll_estFiltreParLePerimetre() throws Exception {
        Activite a7 = new Activite();
        a7.setIdActivite(7L);
        Activite a9 = new Activite();
        a9.setIdActivite(9L);
        when(activiteRepository.findAllWithGroupements()).thenReturn(List.of(a7, a9));
        // Le périmètre filtre réellement la liste (activité 9 hors périmètre)
        when(scope.activites(any())).thenAnswer(inv -> {
            List<Activite> in = inv.getArgument(0);
            return in.stream().filter(a -> Long.valueOf(7L).equals(a.getIdActivite())).toList();
        });

        mockMvc.perform(MockMvcRequestBuilders.get("/api/activites")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].idActivite").value(7));
    }

    @Test
    void getById_passeLeGardePourLeStaffSansRestriction() throws Exception {
        // Staff global : le vrai ScopeService.requireActivite ne lève jamais
        Activite a = new Activite();
        a.setIdActivite(99L);
        a.setNomActivite("Autre region");
        when(service.getById(99L)).thenReturn(a);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/activites/99")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isOk());
    }
}
