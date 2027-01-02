package org.solohotseApi.service;

import io.minio.GetObjectArgs;
import io.minio.GetObjectResponse;
import io.minio.MinioClient;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import org.junit.jupiter.api.Test;
import org.solohotseApi.entity.Media;
import org.solohotseApi.entity.MediaFichier;
import org.solohotseApi.repository.MediaFichierRepository;
import org.solohotseApi.repository.MediaLienRepository;
import org.solohotseApi.repository.MediaMetadonneesRepository;
import org.solohotseApi.repository.MediaRepository;
import org.solohotseApi.repository.MediaTraitementRepository;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.ByteArrayInputStream;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verrouille le contrat de {@code MediaService.confirmUpload} :
 * <ul>
 *   <li>vérification MinIO (taille) + type réel via Tika ;</li>
 *   <li>le média passe en {@code EN_ATTENTE_VALIDATION} ;</li>
 *   <li>le pipeline n'est PAS enfilé à la confirmation (un admin doit valider) ;</li>
 *   <li>un type non autorisé est rejeté (REJETE + binaire supprimé + SecurityException).</li>
 * </ul>
 */
class MediaServiceConfirmUploadTest {

    private static final byte[] JPEG = {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 'J', 'F', 'I', 'F', 0x00, 0x01, 0x01, 0x00,
            0x00, 0x01, 0x00, 0x01, 0x00, 0x00
    };
    private static final byte[] ZIP = {
            0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00, 0x08, 0x00,
            0x00, 0x00, 0x21, 0x00, 0x00, 0x00, 0x64, 0x61, 0x74, 0x61
    };

    private final MinioClient minio = mock(MinioClient.class);
    private final MediaRepository mediaRepo = mock(MediaRepository.class);
    private final MediaFichierRepository fichierRepo = mock(MediaFichierRepository.class);
    private final MediaLienRepository lienRepo = mock(MediaLienRepository.class);
    private final MediaTraitementRepository traitementRepo = mock(MediaTraitementRepository.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final MediaMetadonneesRepository metadonneesRepo = mock(MediaMetadonneesRepository.class);

    private final MediaService service = new MediaService(
            minio, "bucket-test", 15, 1,   // plafond volontairement réduit : 1 Mo
            mediaRepo, fichierRepo, lienRepo, traitementRepo, notificationService, metadonneesRepo, messages());

    /** Flux GetObjectResponse qui délègue à un ByteArrayInputStream réel (Tika lit de vrais octets). */
    private GetObjectResponse flux(byte[] donnees) throws Exception {
        GetObjectResponse resp = mock(GetObjectResponse.class);
        ByteArrayInputStream in = new ByteArrayInputStream(donnees);
        when(resp.read()).thenAnswer(inv -> in.read());
        when(resp.read(any(byte[].class))).thenAnswer(inv -> in.read((byte[]) inv.getArgument(0)));
        when(resp.read(any(byte[].class), anyInt(), anyInt())).thenAnswer(
                inv -> in.read((byte[]) inv.getArgument(0), inv.getArgument(1), inv.getArgument(2)));
        when(resp.available()).thenReturn(in.available());
        when(resp.skip(anyLong())).thenAnswer(inv -> in.skip(inv.getArgument(0)));
        when(resp.markSupported()).thenReturn(false);
        doAnswer(inv -> { in.mark(inv.getArgument(0)); return null; }).when(resp).mark(anyInt());
        doAnswer(inv -> { in.reset(); return null; }).when(resp).reset();
        return resp;
    }

    private Media mediaAvecOriginal() {
        Media media = new Media();
        media.setIdMedia(1L);
        media.setStatut(Media.MediaStatut.EN_ATTENTE);
        when(mediaRepo.findById(1L)).thenReturn(Optional.of(media));

        MediaFichier original = new MediaFichier();
        original.setIdFichier(10L);
        original.setVariante(MediaFichier.Variante.ORIGINAL.name());
        original.setCleObjet("media/1/original.jpg");
        when(fichierRepo.findByMedia_IdMediaAndVariante(1L, MediaFichier.Variante.ORIGINAL.name()))
                .thenReturn(Optional.of(original));
        return media;
    }

    @Test
    void confirmUpload_passeEnAttenteValidation_sansLancerLePipeline() throws Exception {
        Media media = mediaAvecOriginal();

        StatObjectResponse stat = mock(StatObjectResponse.class);
        when(stat.size()).thenReturn(12345L);
        when(minio.statObject(any(StatObjectArgs.class))).thenReturn(stat);
        // NB : le flux est créé HORS du when() — stubber un mock pendant un
        // stubbing en cours lève UnfinishedStubbingException
        GetObjectResponse jpeg = flux(JPEG);
        when(minio.getObject(any(GetObjectArgs.class))).thenReturn(jpeg);

        service.confirmUpload(1L);

        // Taille MinIO relevée, type réel détecté via Tika
        assertThat(media.getStatut()).isEqualTo(Media.MediaStatut.EN_ATTENTE_VALIDATION);
        ArgumentCaptor<Media> captor = ArgumentCaptor.forClass(Media.class);
        verify(mediaRepo).save(captor.capture());
        assertThat(captor.getValue().getStatut()).isEqualTo(Media.MediaStatut.EN_ATTENTE_VALIDATION);
        assertThat(original(fichierRepo).getTailleOctets()).isEqualTo(12345L);
        assertThat(original(fichierRepo).getMimeType()).isEqualTo("image/jpeg");

        // Le pipeline n'est PAS enfilé à la confirmation : un admin doit valider
        verify(traitementRepo, never()).save(any());
    }

    @Test
    void confirmUpload_typeNonAutorise_rejeteEtNeLancePasLePipeline() throws Exception {
        Media media = mediaAvecOriginal();

        StatObjectResponse stat = mock(StatObjectResponse.class);
        when(stat.size()).thenReturn(500L);
        when(minio.statObject(any(StatObjectArgs.class))).thenReturn(stat);
        GetObjectResponse zip = flux(ZIP);
        when(minio.getObject(any(GetObjectArgs.class))).thenReturn(zip);

        assertThatThrownBy(() -> service.confirmUpload(1L))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("non autorisé");

        // Le binaire interdit est supprimé et le média rejeté
        verify(minio).removeObject(any(RemoveObjectArgs.class));
        ArgumentCaptor<Media> captor = ArgumentCaptor.forClass(Media.class);
        verify(mediaRepo).save(captor.capture());
        assertThat(captor.getValue().getStatut()).isEqualTo(Media.MediaStatut.REJETE);
        verify(notificationService).mediaRejete(eq(media), isNull(), contains("non autorisé"));

        verify(traitementRepo, never()).save(any());
    }

    @Test
    void confirmUpload_mediaIntrouvable_repondException() {
        when(mediaRepo.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.confirmUpload(404L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("introuvable");

        verify(traitementRepo, never()).save(any());
    }

    @Test
    void confirmUpload_tailleReelleAuDelaDuPlafond_rejeteEtSupprimeLeBinaire() throws Exception {
        Media media = mediaAvecOriginal();

        // La taille déclarée était honnête, mais le PUT a déposé 2 Mo (> 1 Mo)
        StatObjectResponse stat = mock(StatObjectResponse.class);
        when(stat.size()).thenReturn(2L * 1024 * 1024);
        when(minio.statObject(any(StatObjectArgs.class))).thenReturn(stat);

        assertThatThrownBy(() -> service.confirmUpload(1L))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("trop volumineux");

        verify(minio).removeObject(any(RemoveObjectArgs.class));
        ArgumentCaptor<Media> captor = ArgumentCaptor.forClass(Media.class);
        verify(mediaRepo).save(captor.capture());
        assertThat(captor.getValue().getStatut()).isEqualTo(Media.MediaStatut.REJETE);
        verify(notificationService).mediaRejete(eq(media), isNull(), contains("trop volumineux"));
        verify(traitementRepo, never()).save(any());
        // Pas de lecture Tika : on a refusé avant toute autre vérification
        verify(minio, never()).getObject(any(GetObjectArgs.class));
    }

    @Test
    void prepareUpload_tailleDeclareeHorsPlafond_estRefusee() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(1L, null, java.util.List.of()));

        assertThatThrownBy(() -> service.prepareUpload("gros.zip", "application/zip",
                2L * 1024 * 1024, "Trop gros", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("trop volumineux");

        verify(mediaRepo, never()).save(any());
        verify(fichierRepo, never()).save(any());
        verify(minio, never()).getPresignedObjectUrl(any());
        SecurityContextHolder.clearContext();
    }

    private MediaFichier original(MediaFichierRepository repo) {
        return repo.findByMedia_IdMediaAndVariante(1L, MediaFichier.Variante.ORIGINAL.name())
                .orElseThrow();
    }

    private static org.solohotseApi.i18n.Messages messages() {
        org.springframework.context.i18n.LocaleContextHolder.setDefaultLocale(java.util.Locale.FRENCH);
        org.springframework.context.support.ReloadableResourceBundleMessageSource s =
                new org.springframework.context.support.ReloadableResourceBundleMessageSource();
        s.setBasename("classpath:/messages");
        s.setDefaultEncoding("UTF-8");
        s.setFallbackToSystemLocale(false);
        return new org.solohotseApi.i18n.Messages(s);
    }

    @Test
    void confirmUpload_dejaSoumis_repond409() {
        Media media = mediaAvecOriginal();
        media.setStatut(Media.MediaStatut.EN_ATTENTE_VALIDATION);

        assertThatThrownBy(() -> service.confirmUpload(1L))
                .isInstanceOfSatisfying(org.springframework.web.server.ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(409));
        verify(mediaRepo, never()).save(any());
    }

    @Test
    void confirmUpload_dejaPublie_repond409() {
        Media media = mediaAvecOriginal();
        media.setStatut(Media.MediaStatut.PRET);

        assertThatThrownBy(() -> service.confirmUpload(1L))
                .isInstanceOfSatisfying(org.springframework.web.server.ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(409));
        verify(notificationService, never()).mediaSoumis(any(), any());
    }

    @Test
    void confirmUpload_rejete_estReconfirable() throws Exception {
        Media media = mediaAvecOriginal();
        media.setStatut(Media.MediaStatut.REJETE);

        StatObjectResponse stat = mock(StatObjectResponse.class);
        when(stat.size()).thenReturn(12345L);
        when(minio.statObject(any(StatObjectArgs.class))).thenReturn(stat);
        GetObjectResponse jpeg = flux(JPEG);
        when(minio.getObject(any(GetObjectArgs.class))).thenReturn(jpeg);

        service.confirmUpload(1L);

        // La garde 409 ne bloque pas le rework : le média repart en validation
        assertThat(media.getStatut()).isEqualTo(Media.MediaStatut.EN_ATTENTE_VALIDATION);
    }
}
