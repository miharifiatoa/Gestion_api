package org.solohotseApi.controller;

import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.dto.media.MediaDto;
import org.solohotseApi.entity.Media;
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

    private Page<MediaDto> pageVide() {
        return new PageImpl<>(List.of());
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
