package org.solohotseApi.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.entity.Notification;
import org.solohotseApi.repository.NotificationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Sécurité des notifications :
 * <ul>
 *   <li>l'audience ADMIN n'est visible que du staff (jamais d'un client) ;</li>
 *   <li>le marquage « lu » est réservé au destinataire (ou audience visible).</li>
 * </ul>
 */
class NotificationServiceSecuriteTest {

    private final NotificationRepository repo = mock(NotificationRepository.class);
    private final NotificationService service = new NotificationService(repo);

    @AfterEach
    void nettoyerContexte() {
        SecurityContextHolder.clearContext();
    }

    private static void authEnTantQue(Long idActeur, String roleCode) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                idActeur, null, List.of(new SimpleGrantedAuthority(roleCode))));
    }

    @Test
    void client_neVoitPasLesNotificationsAudienceAdmin() {
        authEnTantQue(2L, "CLIENT");
        when(repo.inbox(eq(2L), eq(false), any(Pageable.class))).thenReturn(Page.empty());

        service.inbox(2L, PageRequest.of(0, 20));

        verify(repo).inbox(eq(2L), eq(false), any(Pageable.class));
        verify(repo, never()).inbox(eq(2L), eq(true), any(Pageable.class));
    }

    @Test
    void staffVoitLesNotificationsAudienceAdmin() {
        authEnTantQue(1L, "ADMIN");
        when(repo.inbox(eq(1L), eq(true), any(Pageable.class))).thenReturn(Page.empty());

        service.inbox(1L, PageRequest.of(0, 20));

        verify(repo).inbox(eq(1L), eq(true), any(Pageable.class));
    }

    @Test
    void countNonLues_client_exclutLAudienceAdmin() {
        authEnTantQue(2L, "CLIENT");
        when(repo.countNonLues(2L, false)).thenReturn(3L);

        assertThat(service.countNonLues(2L)).isEqualTo(3L);
        verify(repo).countNonLues(2L, false);
    }

    @Test
    void marquerLue_parUnAutreActeur_estRefuseEtNeModifiePas() {
        authEnTantQue(2L, "CLIENT");
        Notification n = Notification.builder()
                .idNotification(10L)
                .idDestinataire(1L)
                .audience(Notification.Audience.ADMIN)
                .lue(false)
                .build();
        when(repo.findById(10L)).thenReturn(Optional.of(n));

        assertThatThrownBy(() -> service.marquerLue(10L, 2L))
                .isInstanceOf(AccessDeniedException.class);

        verify(repo, never()).save(any());
    }

    @Test
    void marquerLue_parLeDestinataire_marqueLaNotification() {
        authEnTantQue(1L, "STAFF");
        Notification n = Notification.builder()
                .idNotification(10L)
                .idDestinataire(1L)
                .lue(false)
                .build();
        when(repo.findById(10L)).thenReturn(Optional.of(n));

        service.marquerLue(10L, 1L);

        verify(repo).save(n);
        assertThat(n.getLue()).isTrue();
        assertThat(n.getLueLe()).isNotNull();
    }

    @Test
    void marquerLue_audienceAdmin_parUnClient_estRefuse() {
        authEnTantQue(2L, "CLIENT");
        Notification n = Notification.builder()
                .idNotification(11L)
                .audience(Notification.Audience.ADMIN)
                .lue(false)
                .build();
        when(repo.findById(11L)).thenReturn(Optional.of(n));

        assertThatThrownBy(() -> service.marquerLue(11L, 2L))
                .isInstanceOf(AccessDeniedException.class);

        verify(repo, never()).save(any());
    }

    @Test
    void marquerLue_audienceTous_marquePourToutLeMonde() {
        authEnTantQue(2L, "CLIENT");
        Notification n = Notification.builder()
                .idNotification(12L)
                .audience(Notification.Audience.TOUS)
                .lue(false)
                .build();
        when(repo.findById(12L)).thenReturn(Optional.of(n));

        service.marquerLue(12L, 2L);

        verify(repo).save(n);
    }

    @Test
    void marquerLue_notificationInexistante_neFaitRien() {
        authEnTantQue(2L, "CLIENT");
        when(repo.findById(999L)).thenReturn(Optional.empty());

        // ni modification, ni fuite sur l'existence d'une notification d'autrui
        service.marquerLue(999L, 2L);
        verify(repo, never()).save(any());
    }
}
