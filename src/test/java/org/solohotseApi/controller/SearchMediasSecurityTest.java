package org.solohotseApi.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.dto.media.MediaDto;
import org.solohotseApi.entity.Media;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.*;
import org.solohotseApi.security.ScopeService;
import org.solohotseApi.service.MediaSearchService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Sécurité de {@code GET /api/search/medias} (route publique) :
 * les non-staff (anonyme / client) ne doivent voir que les médias PRET
 * et recevoir un DTO stripé (pas de GPS / OCR / clés / mineur / consentement).
 */
@WebMvcTest(controllers = SearchController.class)
class SearchMediasSecurityTest extends BaseWebSecurityTest {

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
    void stubStaffActor() {
        // Le filtre JWT recharge l'acteur en base : un token staff doit résoudre
        // vers un acteur actif avec le rôle STAFF (permissions ALL).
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

    private Page<MediaDto> pageVide() {
        return new PageImpl<>(List.of());
    }

    @Test
    void tailleDePageExcessive_estPlafonnee() throws Exception {
        when(mediaSearchService.search(any(), any(), eq(true))).thenReturn(pageVide());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/search/medias")
                        .param("size", "100000"))
                .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<PageRequest> cap = org.mockito.ArgumentCaptor.forClass(PageRequest.class);
        verify(mediaSearchService).search(any(Specification.class), cap.capture(), eq(true));
        assertThat(cap.getValue().getPageSize()).isLessThanOrEqualTo(50);
    }

    @Test
    void anonymeRechercheMedias_appelleLeServiceEnVuePublique() throws Exception {
        when(mediaSearchService.search(any(), any(), eq(true))).thenReturn(pageVide());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/search/medias"))
                .andExpect(status().isOk());

        // publicView=true pour un anonyme
        verify(mediaSearchService).search(any(Specification.class), any(), eq(true));
    }

    @Test
    void clientRechercheMedias_appelleLeServiceEnVuePublique() throws Exception {
        when(mediaSearchService.search(any(), any(), eq(true))).thenReturn(pageVide());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/search/medias")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isOk());

        verify(mediaSearchService).search(any(Specification.class), any(), eq(true));
    }

    @Test
    void staffRechercheMedias_appelleLeServiceEnVueInterne() throws Exception {
        when(mediaSearchService.search(any(), any(), eq(false))).thenReturn(pageVide());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/search/medias")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isOk());

        verify(mediaSearchService).search(any(Specification.class), any(), eq(false));
    }

    @Test
    void staffPeutFiltrerParStatut() throws Exception {
        when(mediaSearchService.search(any(), any(), eq(false))).thenReturn(pageVide());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/search/medias")
                        .param("statut", Media.MediaStatut.EN_ATTENTE_VALIDATION.name())
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isOk());

        verify(mediaSearchService).search(any(Specification.class), any(), eq(false));
    }
}
