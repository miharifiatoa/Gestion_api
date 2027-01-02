package org.solohotseApi.service;

import io.minio.MinioClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.entity.Media;
import org.solohotseApi.entity.MediaFichier;
import org.solohotseApi.repository.MediaFichierRepository;
import org.solohotseApi.repository.MediaRepository;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * F-20 : les dépôts {@code EN_ATTENTE} jamais confirmés au-delà de la fenêtre
 * sont purgés (lignes + objets MinIO) ; les dépôts récents ou plus avancés dans
 * le pipeline ne sont jamais touchés ; un échec MinIO n'interrompt pas la purge.
 */
class MediaOrphanCleanerTest {

    private final MinioClient minio = mock(MinioClient.class);
    private final MediaFichierRepository fichierRepo = mock(MediaFichierRepository.class);
    private final MediaRepository mediaRepo = mock(MediaRepository.class);
    private MediaOrphanCleaner cleaner;

    @BeforeEach
    void init() {
        cleaner = new MediaOrphanCleaner(minio, "bucket-test", fichierRepo, mediaRepo);
        ReflectionTestUtils.setField(cleaner, "purgeApresHeures", 24);
    }

    private Media depote(Media.MediaStatut statut, LocalDateTime creeLe, long id) {
        Media m = new Media();
        m.setIdMedia(id);
        m.setStatut(statut);
        m.setCreeLe(creeLe);
        return m;
    }

    @Test
    void depotsExpires_lignesEtObjetsSupprimes() throws Exception {
        Media vieux = depote(Media.MediaStatut.EN_ATTENTE, LocalDateTime.now().minusHours(48), 7L);
        MediaFichier f = new MediaFichier();
        f.setCleObjet("media/7/original.jpg");
        when(mediaRepo.findByStatutAndCreeLeBefore(org.mockito.ArgumentMatchers.eq(Media.MediaStatut.EN_ATTENTE), any(LocalDateTime.class)))
                .thenReturn(List.of(vieux));
        when(fichierRepo.findByMedia_IdMedia(7L)).thenReturn(List.of(f));

        cleaner.purgerDepotsEnAttenteExpires();

        verify(minio).removeObject(any(io.minio.RemoveObjectArgs.class));
        verify(fichierRepo).deleteByMedia_IdMedia(7L);
        verify(mediaRepo).delete(vieux);
    }

    @Test
    void depotsRecentsOuPlusAvances_neSontJamaisTouchees() throws Exception {
        // La requête repository ne retourne QUE les EN_ATTENTE au-delà de la fenêtre :
        // un média récent ou PRET n'apparaît pas dans le résultat.
        when(mediaRepo.findByStatutAndCreeLeBefore(org.mockito.ArgumentMatchers.eq(Media.MediaStatut.EN_ATTENTE), any(LocalDateTime.class)))
                .thenReturn(List.of());

        cleaner.purgerDepotsEnAttenteExpires();

        verify(fichierRepo, never()).deleteByMedia_IdMedia(any());
        verify(mediaRepo, never()).delete(any(Media.class));
        verify(minio, never()).removeObject(any(io.minio.RemoveObjectArgs.class));
        verify(mediaRepo, never()).findByStatutAndCreeLeBefore(
                org.mockito.ArgumentMatchers.eq(Media.MediaStatut.PRET), any(LocalDateTime.class));
    }

    @Test
    void echecMinio_laPurgeContinueSurLesAutresMedias() throws Exception {
        Media m1 = depote(Media.MediaStatut.EN_ATTENTE, LocalDateTime.now().minusHours(48), 1L);
        Media m2 = depote(Media.MediaStatut.EN_ATTENTE, LocalDateTime.now().minusHours(48), 2L);
        when(mediaRepo.findByStatutAndCreeLeBefore(org.mockito.ArgumentMatchers.eq(Media.MediaStatut.EN_ATTENTE), any(LocalDateTime.class)))
                .thenReturn(List.of(m1, m2));
        MediaFichier f1 = new MediaFichier();
        f1.setCleObjet("media/1/original.jpg");
        MediaFichier f2 = new MediaFichier();
        f2.setCleObjet("media/2/original.jpg");
        when(fichierRepo.findByMedia_IdMedia(1L)).thenReturn(List.of(f1));
        when(fichierRepo.findByMedia_IdMedia(2L)).thenReturn(List.of(f2));
        doThrow(new RuntimeException("MinIO indisponible"))
                .doNothing()
                .when(minio).removeObject(any(io.minio.RemoveObjectArgs.class));

        assertDoesNotThrow(() -> cleaner.purgerDepotsEnAttenteExpires());

        verify(mediaRepo).delete(m1);   // l'échec objet n'empêche pas la suppression des lignes
        verify(mediaRepo).delete(m2);
    }

    @Test
    void fichierSansCleObjet_neProvoquePasDAppelMinio() throws Exception {
        Media vieux = depote(Media.MediaStatut.EN_ATTENTE, LocalDateTime.now().minusHours(48), 7L);
        MediaFichier f = new MediaFichier();   // cleObjet null
        when(mediaRepo.findByStatutAndCreeLeBefore(org.mockito.ArgumentMatchers.eq(Media.MediaStatut.EN_ATTENTE), any(LocalDateTime.class)))
                .thenReturn(List.of(vieux));
        when(fichierRepo.findByMedia_IdMedia(7L)).thenReturn(List.of(f));
        when(fichierRepo.findById(any())).thenReturn(Optional.empty());

        assertDoesNotThrow(() -> cleaner.purgerDepotsEnAttenteExpires());

        verify(minio, never()).removeObject(any(io.minio.RemoveObjectArgs.class));
        verify(mediaRepo).delete(vieux);
    }
}
