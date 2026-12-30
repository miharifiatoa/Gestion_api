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
            if (!minio.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                minio.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
        };
    }
}