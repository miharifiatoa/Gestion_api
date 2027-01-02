package org.solohotseApi.service;

import io.minio.messages.DeleteObject;
import io.minio.ListObjectsArgs;
import io.minio.MinioClient;
import io.minio.RemoveObjectsArgs;
import io.minio.Result;
import io.minio.messages.DeleteError;
import io.minio.messages.Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.solohotseApi.repository.MediaFichierRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class MediaOrphanCleaner {

    private static final Logger log = LoggerFactory.getLogger(MediaOrphanCleaner.class);

    private final MinioClient minioClient;
    private final String bucketName;
    private final MediaFichierRepository fichierRepo;
    private final org.solohotseApi.repository.MediaRepository mediaRepo;

    /** F-20 : âge minimal d'un dépôt EN_ATTENTE non confirmé avant purge (heures). */
    @Value("${app.upload.purge-apres-heures:24}")
    private int purgeApresHeures;

    public MediaOrphanCleaner(MinioClient minioClient,
                              @Value("${minio.bucket}") String bucketName,
                              MediaFichierRepository fichierRepo,
                              org.solohotseApi.repository.MediaRepository mediaRepo) {
        this.minioClient = minioClient;
        this.bucketName = bucketName;
        this.fichierRepo = fichierRepo;
        this.mediaRepo = mediaRepo;
    }

    /**
     * F-20 : purge des dépôts {@code EN_ATTENTE} jamais confirmés au-delà de la
     * fenêtre (lignes en base + objets MinIO associés). Auparavant ces lignes
     * étaient seulement signalées par {@link #detectOrphans()}, jamais purgées.
     * Chaque média est traité isolément : un échec n'interrompt pas les autres.
     */
    @Scheduled(cron = "0 30 3 * * MON")
    @org.springframework.transaction.annotation.Transactional
    public void purgerDepotsEnAttenteExpires() {
        java.time.LocalDateTime limite = java.time.LocalDateTime.now().minusHours(Math.max(1, purgeApresHeures));
        List<org.solohotseApi.entity.Media> expires =
                mediaRepo.findByStatutAndCreeLeBefore(org.solohotseApi.entity.Media.MediaStatut.EN_ATTENTE, limite);
        for (org.solohotseApi.entity.Media m : expires) {
            try {
                for (org.solohotseApi.entity.MediaFichier f : fichierRepo.findByMedia_IdMedia(m.getIdMedia())) {
                    supprimerObjet(f.getCleObjet());   // échec MinIO = warning, l'objet sera repris par detectOrphans
                }
                fichierRepo.deleteByMedia_IdMedia(m.getIdMedia());
                mediaRepo.delete(m);
                log.info("Dépôt EN_ATTENTE expiré purgé : média #{}", m.getIdMedia());
            } catch (Exception e) {
                log.warn("Purge impossible du dépôt expiré #{} : {}", m.getIdMedia(), e.toString());
            }
        }
    }

    private void supprimerObjet(String cleObjet) {
        if (cleObjet == null || cleObjet.isBlank()) return;
        try {
            minioClient.removeObject(io.minio.RemoveObjectArgs.builder()
                    .bucket(bucketName).object(cleObjet).build());
        } catch (Exception e) {
            log.warn("Objet MinIO non supprimé lors de la purge ({}) : {}", cleObjet, e.toString());
        }
    }

    /** Tous les lundis à 3h du matin. */
    @Scheduled(cron = "0 0 3 * * MON")
    public void detectOrphans() {
        try {
            // 1) Clés en base
            Set<String> dbKeys = new HashSet<>(fichierRepo.findAllKeys());

            // 2) Clés dans MinIO (uniquement le préfixe "media/")
            Set<String> minioKeys = new HashSet<>();
            Iterable<Result<Item>> objects = minioClient.listObjects(
                    ListObjectsArgs.builder().bucket(bucketName).prefix("media/").recursive(true).build());
            for (Result<Item> r : objects) {
                minioKeys.add(r.get().objectName());
            }

            // 3) Fichiers dans MinIO sans ligne en base → à supprimer
            Set<String> orphelinsMinio = new HashSet<>(minioKeys);
            orphelinsMinio.removeAll(dbKeys);

            // 4) Lignes en base sans fichier dans MinIO → à signaler
            Set<String> orphelinsDb = new HashSet<>(dbKeys);
            orphelinsDb.removeAll(minioKeys);

            // 5) Suppression des orphelins MinIO en batch
            if (!orphelinsMinio.isEmpty()) {
                List<DeleteObject> toDelete = orphelinsMinio.stream().map(DeleteObject::new).toList();
                Iterable<Result<DeleteError>> results = minioClient.removeObjects(
                        RemoveObjectsArgs.builder().bucket(bucketName).objects(toDelete).build());
                int nb = 0;
                for (Result<DeleteError> r : results) {
                    DeleteError e = r.get();
                    log.warn("Échec suppression orphelin {} : {}", e.objectName(), e.message());
                    nb++;
                }
                log.info("Orphelins MinIO supprimés : {} (échecs : {})", orphelinsMinio.size() - nb, nb);
            }

            // 6) Signaler les lignes cassées (ne pas supprimer automatiquement)
            if (!orphelinsDb.isEmpty()) {
                log.warn("{} lignes media_fichier pointent vers des objets MinIO absents : {}",
                        orphelinsDb.size(), orphelinsDb.stream().limit(20).toList());
            }

            log.info("Scan orphelins terminé : {} objets MinIO, {} clés en base", minioKeys.size(), dbKeys.size());
        } catch (Exception e) {
            log.error("Scan orphelins échoué", e);
        }
    }
}