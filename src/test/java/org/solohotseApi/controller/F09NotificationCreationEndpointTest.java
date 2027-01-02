package org.solohotseApi.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.BaseWebSecurityTest;
import org.solohotseApi.dto.notification.NotificationDto;
import org.solohotseApi.entity.Notification;
import org.solohotseApi.service.NotificationService;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * F-09 : POST /api/notifications — réservé au staff NOTIFICATION_WRITE ;
 * type inconnu → 400 {message} (via le mapping F-10 de IllegalArgumentException).
 */
@WebMvcTest(controllers = NotificationController.class)
class F09NotificationCreationEndpointTest extends BaseWebSecurityTest {

    @MockBean private NotificationService service;

    @BeforeEach
    void stubActeurs() {
        stubActeurActif(1L, "STAFF", org.solohotseApi.entity.RoleActeur.Permission.NOTIFICATION_WRITE);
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
    void staffNotifWrite_creeUneNotificationDirecte() throws Exception {
        Notification n = Notification.builder()
                .type(Notification.Type.MEDIA_VALIDE)
                .idDestinataire(9L)
                .titre("Bonjour").message("Votre média est validé")
                .build();
        when(service.creerDepuis(any(NotificationService.CreationDemande.class)))
                .thenReturn(NotificationDto.from(n));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/notifications")
                        .header("Authorization",
                                bearerStaff("STAFF", java.util.Set.of("NOTIFICATION_WRITE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"MEDIA_VALIDE\",\"idDestinataire\":9,"
                                + "\"titre\":\"Bonjour\",\"message\":\"Votre média est validé\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.titre").value("Bonjour"));
    }

    @Test
    void typeInconnu_repond400AvecMessage() throws Exception {
        when(service.creerDepuis(any(NotificationService.CreationDemande.class)))
                .thenThrow(new IllegalArgumentException("type de notification inconnu : ZZZ"));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/notifications")
                        .header("Authorization",
                                bearerStaff("STAFF", java.util.Set.of("NOTIFICATION_WRITE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"ZZZ\",\"titre\":\"x\",\"message\":\"y\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("type de notification inconnu : ZZZ"));
    }

    @Test
    void clientSansNotificationWrite_repond403() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/api/notifications")
                        .header("Authorization", bearerClient())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"MEDIA_VALIDE\",\"titre\":\"x\",\"message\":\"y\"}"))
                .andExpect(status().isForbidden());
    }
}
