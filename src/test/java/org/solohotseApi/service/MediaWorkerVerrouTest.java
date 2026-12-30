package org.solohotseApi.service;

import io.minio.GetObjectArgs;
import io.minio.GetObjectResponse;
import io.minio.MinioClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.entity.Media;
import org.solohotseApi.entity.MediaFichier;
import org.solohotseApi.entity.MediaTraitement;
import org.solohotseApi.repository.MediaFichierRepository;
import org.solohotseApi.repository.MediaMetadonneesRepository;
import org.solohotseApi.repository.MediaRepository;
import org.solohotseApi.repository.MediaTraitementRepository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * MediaWorker : verrouillage et transaction.
 * <ul>
 *   <li>RÉSERVATION transactionnelle : les tâches passent RUNNING (persisté)
 *       AVANT le travail — une seconde instance ne les voit plus (PENDING) ;</li>
 *   <li>chaque tâche s'exécute dans sa propre transaction (TransactionTemplate
 *       explicite — l'ancien @Transactional REQUIRES_NEW était court-circuité
 *       par l'auto-invocation de drain()) ;</li>
 *   <li>les RUNNING bloqués (worker mort) sont repris après 30 min.</li>
 * </ul>
 */
class MediaWorkerVerrouTest {

    private final MinioClient minio = mock(MinioClient.class);
    private final MediaTraitementRepository traitementRepo = mock(MediaTraitementRepository.class);
    private final MediaRepository mediaRepo = mock(MediaRepository.class);
    private final MediaFichierRepository fichierRepo = mock(MediaFichierRepository.class);
    private final MediaMetadonneesRepository metadonneesRepo = mock(MediaMetadonneesRepository.class);
    private final MediaSerieService serieService = mock(MediaSerieService.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);

    private MediaWorker worker;

    @BeforeEach
    void setUp() {
        when(txManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(new SimpleTransactionStatus());
        worker = new MediaWorker(minio, "bucket-test", traitementRepo, mediaRepo,
                fichierRepo, metadonneesRepo, serieService, notificationService,
                false, "/tmp/clamd.ctl", txManager);
    }

    // ── fixtures ─────────────────────────────────────────────────────────

    private MediaTraitement tache(Long id, String etape) {
        return MediaTraitement.builder()
                .idTraitement(id).idMedia(1L).etape(etape)
                .statut("PENDING")
                .build();
    }

    private Media mediaEnTraitement() {
        Media m = new Media();
        m.setIdMedia(1L);
        m.setTypeMedia(Media.MediaType.PHOTO);
        m.setStatut(Media.MediaStatut.EN_TRAITEMENT);
        when(mediaRepo.findById(1L)).thenReturn(Optional.of(m));
        return m;
    }

    private void originalAvecOctets(byte[] donnees) throws Exception {
        MediaFichier original = MediaFichier.builder()
                .idFichier(10L).media(mediaEnTraitement())
                .variante(MediaFichier.Variante.ORIGINAL.name())
                .cleObjet("media/1/orig.jpg")
                .build();
        when(fichierRepo.findByMedia_IdMediaAndVariante(1L, "ORIGINAL"))
                .thenReturn(Optional.of(original));

        GetObjectResponse resp = mock(GetObjectResponse.class);
        ByteArrayInputStream in = new ByteArrayInputStream(donnees);
        when(resp.read()).thenAnswer(inv -> in.read());
        when(resp.read(any(byte[].class))).thenAnswer(inv -> in.read((byte[]) inv.getArgument(0)));
        when(resp.read(any(byte[].class), anyInt(), anyInt())).thenAnswer(
                inv -> in.read((byte[]) inv.getArgument(0),
                        (int) inv.getArgument(1), (int) inv.getArgument(2)));
        when(resp.available()).thenReturn(in.available());
        when(minio.getObject(any(GetObjectArgs.class))).thenReturn(resp);
    }

    /** Toutes les variantes critiques présentes + aucun PENDING/RUNNING restant. */
    private void finalizePretPossible() {
        when(traitementRepo.countByIdMediaAndStatutIn(eq(1L), any())).thenReturn(0L);
        when(fichierRepo.findByMedia_IdMediaAndVariante(1L, "APERCU"))
                .thenReturn(Optional.of(new MediaFichier()));
        when(fichierRepo.findByMedia_IdMediaAndVariante(1L, "MINIATURE"))
                .thenReturn(Optional.of(new MediaFichier()));
        when(fichierRepo.findByMedia_IdMediaAndVariante(1L, "WEB"))
                .thenReturn(Optional.of(new MediaFichier()));
        when(serieService.autoAttach(any())).thenReturn(0);
    }

    // ── réservation + traitement ─────────────────────────────────────────

    @Test
    void drain_reserveLaTacheAvantDeLaTraiter() throws Exception {
        MediaTraitement t = tache(7L, "HASH");
        when(traitementRepo.lockPending(3)).thenReturn(List.of(t));
        when(traitementRepo.findById(7L)).thenReturn(Optional.of(t));
        originalAvecOctets(new byte[]{1, 2, 3, 4});
        finalizePretPossible();
        Media m = mediaEnTraitement();
        when(mediaRepo.findById(1L)).thenReturn(Optional.of(m));

        worker.drain();

        // La réservation a bien posé RUNNING + horodatage sur la tâche retournée
        assertThat(t.getStatut()).isEqualTo("DONE");          // traitée ensuite
        assertThat(t.getDemarreLe()).isNotNull();
        verify(traitementRepo).reprendreLesBloques(any(LocalDateTime.class));
        verify(fichierRepo).save(any(MediaFichier.class));    // hash écrit
        assertThat(m.getStatut()).isEqualTo(Media.MediaStatut.PRET);
        verify(notificationService).mediaPret(m);
    }

    @Test
    void secondDrain_neRetraitePasLesTachesDejaReservees() throws Exception {
        // Première passe : une tâche traitée
        MediaTraitement t = tache(7L, "HASH");
        when(traitementRepo.lockPending(3)).thenReturn(List.of(t))
                .thenReturn(List.of());                       // second appel : elle est RUNNING
        when(traitementRepo.findById(7L)).thenReturn(Optional.of(t));
        originalAvecOctets(new byte[]{1, 2, 3, 4});
        finalizePretPossible();
        Media m = mediaEnTraitement();
        when(mediaRepo.findById(1L)).thenReturn(Optional.of(m));

        worker.drain();
        worker.drain();                                       // rien à reprendre

        // La notification n'est publiée qu'UNE fois (pas de double traitement)
        verify(notificationService, org.mockito.Mockito.times(1)).mediaPret(any());
    }

    @Test
    void echecDeLEtape_marqueLaTacheFailedEtLeMediaEnEchec() throws Exception {
        MediaTraitement t = tache(7L, "HASH");
        when(traitementRepo.lockPending(3)).thenReturn(List.of(t));
        when(traitementRepo.findById(7L)).thenReturn(Optional.of(t));
        MediaFichier original = MediaFichier.builder()
                .idFichier(10L).variante("ORIGINAL").cleObjet("media/1/orig.jpg").build();
        when(fichierRepo.findByMedia_IdMediaAndVariante(1L, "ORIGINAL"))
                .thenReturn(Optional.of(original));
        when(minio.getObject(any(GetObjectArgs.class))).thenThrow(new java.io.IOException("MinIO down"));
        finalizePretPossible();
        // Le compteur FAILED doit renvoyer 1 (le stub générique any() renverrait 0 → PRET)
        when(traitementRepo.countByIdMediaAndStatutIn(1L, List.of("PENDING", "RUNNING"))).thenReturn(0L);
        when(traitementRepo.countByIdMediaAndStatutIn(1L, List.of("FAILED"))).thenReturn(1L);
        Media m = mediaEnTraitement();
        when(mediaRepo.findById(1L)).thenReturn(Optional.of(m));

        worker.drain();

        assertThat(t.getStatut()).isEqualTo("FAILED");
        assertThat(t.getErreur()).isNotBlank();
        assertThat(t.getTermineLe()).isNotNull();
        assertThat(m.getStatut()).isEqualTo(Media.MediaStatut.ECHEC);
        verify(notificationService).mediaEchec(m, 1);
    }

    @Test
    void etapeInconnue_estMarqueeFailed() throws Exception {
        MediaTraitement t = tache(7L, "MAGIE");
        when(traitementRepo.lockPending(3)).thenReturn(List.of(t));
        when(traitementRepo.findById(7L)).thenReturn(Optional.of(t));
        finalizePretPossible();
        Media m = mediaEnTraitement();
        when(mediaRepo.findById(1L)).thenReturn(Optional.of(m));

        worker.drain();

        assertThat(t.getStatut()).isEqualTo("FAILED");
        assertThat(t.getErreur()).contains("Étape inconnue");
    }

    // ── finalisation ─────────────────────────────────────────────────────

    @Test
    void variantesCritiquesManquantes_leMediaPasseEnEchec() throws Exception {
        MediaTraitement t = tache(7L, "HASH");
        when(traitementRepo.lockPending(3)).thenReturn(List.of(t));
        when(traitementRepo.findById(7L)).thenReturn(Optional.of(t));
        originalAvecOctets(new byte[]{1, 2, 3});
        // Plus aucune tâche en cours, mais la variante APERCU manque
        when(traitementRepo.countByIdMediaAndStatutIn(eq(1L), any())).thenReturn(0L);
        when(fichierRepo.findByMedia_IdMediaAndVariante(1L, "APERCU")).thenReturn(Optional.empty());
        when(fichierRepo.findByMedia_IdMediaAndVariante(1L, "MINIATURE"))
                .thenReturn(Optional.of(new MediaFichier()));
        when(fichierRepo.findByMedia_IdMediaAndVariante(1L, "WEB"))
                .thenReturn(Optional.of(new MediaFichier()));
        Media m = mediaEnTraitement();
        when(mediaRepo.findById(1L)).thenReturn(Optional.of(m));

        worker.drain();

        assertThat(m.getStatut()).isEqualTo(Media.MediaStatut.ECHEC);
        verify(notificationService).mediaEchec(m, 1);   // 1 variante manquante (APERCU)
    }

    @Test
    void mediaRejete_nEstPasRetrogradeParLaFinalisation() throws Exception {
        MediaTraitement t = tache(7L, "HASH");
        when(traitementRepo.lockPending(3)).thenReturn(List.of(t));
        when(traitementRepo.findById(7L)).thenReturn(Optional.of(t));
        originalAvecOctets(new byte[]{1, 2, 3});
        finalizePretPossible();
        Media m = mediaEnTraitement();
        m.setStatut(Media.MediaStatut.REJETE);           // rejeté entre-temps (modération)
        when(mediaRepo.findById(1L)).thenReturn(Optional.of(m));

        worker.drain();

        assertThat(m.getStatut()).isEqualTo(Media.MediaStatut.REJETE);
        verify(notificationService, never()).mediaPret(any());
        verify(notificationService, never()).mediaEchec(any(), org.mockito.ArgumentMatchers.anyInt());
    }

    // ── reprise des bloqués ──────────────────────────────────────────────

    @Test
    void tachesRunningBloquees_sontReprisesAuProchainTour() {
        when(traitementRepo.reprendreLesBloques(any(LocalDateTime.class))).thenReturn(2);
        when(traitementRepo.lockPending(3)).thenReturn(List.of());

        worker.drain();

        // Les RUNNING bloqués ont été remis PENDING avant la réservation
        verify(traitementRepo).reprendreLesBloques(any(LocalDateTime.class));
        verify(notificationService, never()).mediaPret(any());
    }

    @Test
    void aucuneTacheEnAttente_aucunTraitement() {
        when(traitementRepo.reprendreLesBloques(any(LocalDateTime.class))).thenReturn(0);
        when(traitementRepo.lockPending(3)).thenReturn(List.of());

        worker.drain();

        verify(traitementRepo, never()).findById(anyLong());
    }
}
