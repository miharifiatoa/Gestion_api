package org.solohotseApi.controller;

import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.entity.Media;
import org.solohotseApi.entity.MediaLien;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.MediaRepository;
import org.solohotseApi.security.Scope;
import org.solohotseApi.security.ScopeService;
import org.solohotseApi.service.MediaEditService;
import org.solohotseApi.service.MediaService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.time.LocalDateTime;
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
 * Sécurité de la lecture / suppression / confirmation des médias :
 * <ul>
 *   <li>lecture par id : staff uniquement ; hors modération, un staff ne voit
 *       que ses propres médias, les médias publics, ou les médias liés à son
 *       périmètre (programme / activité / groupement / localisation / bénéficiaire) ;</li>
 *   <li>suppression : auteur ou modération uniquement (symétrique de l'édition) ;</li>
 *   <li>confirmation d'upload : les erreurs métier renvoient 4xx, pas 500.</li>
 * </ul>
 */
@WebMvcTest(controllers = MediaController.class)
class MediaPerimetreSecurityTest extends BaseWebSecurityTest {

    @MockBean private MediaService mediaService;
    @MockBean private MediaEditService mediaEditService;
    @MockBean private MediaRepository mediaRepo;
    @MockBean private ScopeService scope;

    private void stubRole(RoleActeur.Permission... permissions) {
        RoleActeur role = new RoleActeur();
        role.setCode("STAFF");
        role.setDesignationRole("Staff");
        role.setPermissions(Set.of(permissions));
        org.solohotseApi.entity.Acteur staff = new org.solohotseApi.entity.Acteur();
        staff.setIdActeur(1L);
        staff.setActif(true);
        staff.setRole(role);
        when(acteurRepository.findByIdWithRoleAndPersonne(1L)).thenReturn(Optional.of(staff));
    }

    /** Périmètre d'activité 7 uniquement (non global). */
    private void perimetreActivite7() {
        when(scope.get()).thenReturn(new Scope(false,
                Set.of(), Set.of(7L), Set.of(), Set.of(), Set.of(), Set.of(), Set.of()));
    }

    private Media mediaPrive(Long idAuteur, MediaLien... liens) {
        Media m = new Media();
        m.setIdMedia(5L);
        m.setTitre("Photo privée");
        m.setTypeMedia(Media.MediaType.PHOTO);
        m.setStatut(Media.MediaStatut.PRET);
        m.setIdAuteur(idAuteur);
        m.setEstPublic(false);
        m.setLiens(List.of(liens));
        m.setFichiers(List.of());
        return m;
    }

    @Test
    void getOne_mediaSupprime_repond404() throws Exception {
        stubRole(RoleActeur.Permission.MEDIA_WRITE);
        Media m = mediaPrive(1L);
        m.setSupprimeLe(LocalDateTime.now());
        when(mediaRepo.findById(5L)).thenReturn(Optional.of(m));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/media/5")
                        .header("Authorization", bearerStaff("STAFF", Set.of("MEDIA_WRITE"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void getOne_horsPerimetreEtHorsAuteur_repond403() throws Exception {
        stubRole(RoleActeur.Permission.MEDIA_WRITE);
        perimetreActivite7();
        when(mediaRepo.findById(5L)).thenReturn(Optional.of(mediaPrive(99L)));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/media/5")
                        .header("Authorization", bearerStaff("STAFF", Set.of("MEDIA_WRITE"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Média hors de votre périmètre"));
    }

    @Test
    void getOne_lienDansLePerimetre_repond200() throws Exception {
        stubRole(RoleActeur.Permission.MEDIA_WRITE);
        perimetreActivite7();
        MediaLien lien = new MediaLien();
        lien.setIdActivite(7L);
        when(mediaRepo.findById(5L)).thenReturn(Optional.of(mediaPrive(99L, lien)));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/media/5")
                        .header("Authorization", bearerStaff("STAFF", Set.of("MEDIA_WRITE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idMedia").value(5));
    }

    @Test
    void getOne_mediaPublic_repond200MemeHorsPerimetre() throws Exception {
        stubRole(RoleActeur.Permission.MEDIA_WRITE);
        perimetreActivite7();
        Media m = mediaPrive(99L);
        m.setEstPublic(true);
        when(mediaRepo.findById(5L)).thenReturn(Optional.of(m));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/media/5")
                        .header("Authorization", bearerStaff("STAFF", Set.of("MEDIA_WRITE"))))
                .andExpect(status().isOk());
    }

    @Test
    void getOne_sonPropreMedia_repond200() throws Exception {
        stubRole(RoleActeur.Permission.MEDIA_WRITE);
        perimetreActivite7();
        when(mediaRepo.findById(5L)).thenReturn(Optional.of(mediaPrive(1L)));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/media/5")
                        .header("Authorization", bearerStaff("STAFF", Set.of("MEDIA_WRITE"))))
                .andExpect(status().isOk());
    }

    @Test
    void getOne_perimetreGlobal_repond200() throws Exception {
        stubRole(RoleActeur.Permission.ALL);
        when(scope.get()).thenReturn(Scope.all());
        when(mediaRepo.findById(5L)).thenReturn(Optional.of(mediaPrive(99L)));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/media/5")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isOk());
    }

    @Test
    void client_neVoitPasLesMediasInternes() throws Exception {
        stubRole(RoleActeur.Permission.ALL);
        // Le filtre JWT recharge aussi l'acteur client : rôle CLIENT => non staff
        RoleActeur roleClient = new RoleActeur();
        roleClient.setCode("CLIENT");
        roleClient.setDesignationRole("Client");
        roleClient.setPermissions(Set.of(RoleActeur.Permission.MEDIA_READ));
        org.solohotseApi.entity.Acteur client = new org.solohotseApi.entity.Acteur();
        client.setIdActeur(2L);
        client.setActif(true);
        client.setRole(roleClient);
        when(acteurRepository.findByIdWithRoleAndPersonne(2L)).thenReturn(Optional.of(client));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/media/5")
                        .header("Authorization", bearerClient()))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonyme_estRefuse() throws Exception {
        stubRole(RoleActeur.Permission.ALL);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/media/5"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void delete_mediaDAutrui_parContributeur_repond403EtNeSupprimePas() throws Exception {
        stubRole(RoleActeur.Permission.MEDIA_WRITE);
        when(mediaRepo.findById(5L)).thenReturn(Optional.of(mediaPrive(99L)));

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/media/5")
                        .header("Authorization", bearerStaff("STAFF", Set.of("MEDIA_WRITE"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Vous ne pouvez supprimer que vos propres médias"));

        verify(mediaService, never()).deleteMedia(anyLong());
    }

    @Test
    void delete_sonPropreMedia_repond204() throws Exception {
        stubRole(RoleActeur.Permission.MEDIA_WRITE);
        when(mediaRepo.findById(5L)).thenReturn(Optional.of(mediaPrive(1L)));

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/media/5")
                        .header("Authorization", bearerStaff("STAFF", Set.of("MEDIA_WRITE"))))
                .andExpect(status().isNoContent());

        verify(mediaService).deleteMedia(5L);
    }

    @Test
    void delete_mediaDAutrui_parModeration_repond204() throws Exception {
        stubRole(RoleActeur.Permission.ALL);
        when(mediaRepo.findById(5L)).thenReturn(Optional.of(mediaPrive(99L)));

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/media/5")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isNoContent());

        verify(mediaService).deleteMedia(5L);
    }

    @Test
    void delete_mediaIntrouvable_repond404() throws Exception {
        stubRole(RoleActeur.Permission.ALL);
        when(mediaRepo.findById(5L)).thenReturn(Optional.empty());

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/media/5")
                        .header("Authorization", bearerStaff()))
                .andExpect(status().isNotFound());
    }

    @Test
    void confirm_ok_repond204() throws Exception {
        stubRole(RoleActeur.Permission.MEDIA_WRITE);
        when(mediaRepo.findById(5L)).thenReturn(Optional.of(mediaPrive(1L)));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/media/5/confirm")
                        .header("Authorization", bearerStaff("STAFF", Set.of("MEDIA_WRITE"))))
                .andExpect(status().isNoContent());

        verify(mediaService).confirmUpload(5L);
    }

    @Test
    void confirm_parLeModerateur_repond204() throws Exception {
        // Modération = autorités ALL / MEDIA_VALIDER / MEDIA_PUBLIER… (ici ALL)
        stubRole(RoleActeur.Permission.ALL);
        when(mediaRepo.findById(5L)).thenReturn(Optional.of(mediaPrive(99L)));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/media/5/confirm")
                        .header("Authorization", bearerStaff("STAFF", Set.of("ALL"))))
                .andExpect(status().isNoContent());

        verify(mediaService).confirmUpload(5L);
    }

    @Test
    void confirm_parUnContributeurDAutrui_repond403() throws Exception {
        stubRole(RoleActeur.Permission.MEDIA_WRITE);
        when(mediaRepo.findById(5L)).thenReturn(Optional.of(mediaPrive(99L)));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/media/5/confirm")
                        .header("Authorization", bearerStaff("STAFF", Set.of("MEDIA_WRITE"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message")
                        .value("Seul l'auteur du média ou un modérateur peut confirmer l'upload"));

        verify(mediaService, never()).confirmUpload(anyLong());
    }

    @Test
    void confirm_mediaIntrouvable_repond404() throws Exception {
        stubRole(RoleActeur.Permission.MEDIA_WRITE);
        when(mediaRepo.findById(5L)).thenReturn(Optional.empty());

        mockMvc.perform(MockMvcRequestBuilders.post("/api/media/5/confirm")
                        .header("Authorization", bearerStaff("STAFF", Set.of("MEDIA_WRITE"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void confirm_typeNonAutorise_repond403() throws Exception {
        stubRole(RoleActeur.Permission.MEDIA_WRITE);
        when(mediaRepo.findById(5L)).thenReturn(Optional.of(mediaPrive(1L)));
        doThrow(new SecurityException("Type de fichier non autorisé : application/zip"))
                .when(mediaService).confirmUpload(5L);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/media/5/confirm")
                        .header("Authorization", bearerStaff("STAFF", Set.of("MEDIA_WRITE"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Type de fichier non autorisé : application/zip"));
    }
}
