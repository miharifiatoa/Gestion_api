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

    public MediaOrphanCleaner(MinioClient minioClient,
                              @Value("${minio.bucket}") String bucketName,
                              MediaFichierRepository fichierRepo) {
        this.minioClient = minioClient;
        this.bucketName = bucketName;
        this.fichierRepo = fichierRepo;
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