package org.solohotseApi.config;

import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MinioConfig {

    /**
     * L'endpoint doit être l'URL PUBLIQUE (reverse proxy) pour que les URL signées
     * soient utilisables de l'extérieur. Le nom d'hôte fait partie de la signature.
     */
    @Bean
    public MinioClient minioClient(
            @Value("${minio.url}") String endpoint,
            @Value("${minio.access-key}") String accessKey,
            @Value("${minio.secret-key}") String secretKey
    ) {
        return MinioClient.builder()
                .endpoint(endpoint)
                .credentials(accessKey, secretKey)
                .build();
    }
    @Bean
    CommandLineRunner initBucket(MinioClient minio, @Value("${minio.bucket}") String bucket) {
        return args -> {
            // Le stockage objet ne doit pas empêcher le démarrage de l'API :
            // une coupure MinIO au boot ne doit pas rendre l'application
            // irrécupérable (orchestrateur relancera les conteneurs, la première
            // opération média renverra une erreur claire en attendant).
            try {
                if (!minio.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                    minio.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                }
                org.slf4j.LoggerFactory.getLogger(MinioConfig.class)
                        .info("Bucket MinIO « {} » vérifié/créé.", bucket);
            } catch (Exception e) {
                org.slf4j.LoggerFactory.getLogger(MinioConfig.class)
                        .warn("MinIO injoignable au démarrage (bucket « {} » non vérifié) : {}",
                                bucket, e.getMessage());
            }
        };
    }
}