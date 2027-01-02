package org.solohotseApi.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.solohotseApi.entity.Notification;
import org.solohotseApi.repository.NotificationRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Phase 4 — POST /api/notifications : sans destinataire, l'audience est
 * OBLIGATOIRE et explicite (ADMIN ou TOUS) — plus de défaut TOUS implicite.
 *
 * <p>La logique vit dans {@code NotificationService.creerDepuis} : la preuve
 * est faite sur le service réel (repo mocké), pas sur un mock du service.</p>
 */
class NotificationServiceAudienceTest {

    private NotificationRepository repo;
    private NotificationService service;

    @BeforeEach
    void setUp() {
        repo = mock(NotificationRepository.class);
        when(repo.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new NotificationService(repo);
    }

    private NotificationService.CreationDemande demande(Long idDestinataire, String audience) {
        return new NotificationService.CreationDemande("SYSTEME", idDestinataire, audience,
                "Titre", "Message", "systeme", null, null, null);
    }

    @Test
    void sansDestinataire_sansAudience_refuse() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.creerDepuis(demande(null, null)));
        assertTrue(e.getMessage().contains("audience"));
        verify(repo, never()).save(any());
    }

    @Test
    void sansDestinataire_audienceVide_refuse() {
        assertThrows(IllegalArgumentException.class,
                () -> service.creerDepuis(demande(null, "   ")));
        verify(repo, never()).save(any());
    }

    @Test
    void sansDestinataire_audienceInconnue_refuse() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.creerDepuis(demande(null, "PREMIUM")));
        assertTrue(e.getMessage().contains("PREMIUM"));
        verify(repo, never()).save(any());
    }

    @Test
    void sansDestinataire_audienceExpliciteAdmin_enregistree() {
        service.creerDepuis(demande(null, "ADMIN"));

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(repo).save(captor.capture());
        assertEquals(Notification.Audience.ADMIN, captor.getValue().getAudience());
    }

    @Test
    void sansDestinataire_audienceExpliciteTous_enregistree() {
        // TOUS reste possible, mais uniquement s'il est demandé explicitement.
        service.creerDepuis(demande(null, "TOUS"));

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(repo).save(captor.capture());
        assertEquals(Notification.Audience.TOUS, captor.getValue().getAudience());
    }

    @Test
    void avecDestinataire_sansAudience_notificationDirecte() {
        service.creerDepuis(demande(7L, null));

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(repo).save(captor.capture());
        assertEquals(7L, captor.getValue().getIdDestinataire());
        assertEquals(null, captor.getValue().getAudience());
    }
}
