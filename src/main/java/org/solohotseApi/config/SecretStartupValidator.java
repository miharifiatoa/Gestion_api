package org.solohotseApi.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

/**
 * Garde-fou de démarrage : refuse de démarrer si les secrets obligatoires
 * n'ont pas été fournis par l'environnement.
 *
 * <p>Historiquement le profil par défaut « local » chargeait un fichier
 * {@code application-local.properties} versionné contenant des clés réelles
 * (JWT, OTP, MinIO) et ouvrait Swagger. Ce fichier est désormais exclu du VCS
 * et le profil par défaut n'est plus « local ». Ce validateur rend le refus
 * explicite et opérationnel.</p>
 *
 * <p>Les clés sont fournies via les variables d'environnement / propriétés :
 * {@code JWT_SECRET}, {@code OTP_SECRET}, {@code MINIO_ACCESS_KEY},
 * {@code MINIO_SECRET_KEY}, {@code PRIPEO_API_KEY}.</p>
 */
@Configuration
public class SecretStartupValidator {

    private static final Logger log = LoggerFactory.getLogger(SecretStartupValidator.class);

    @Value("${app.jwt.secret:}")
    private String jwtSecret;

    @Value("${app.otp.secret:}")
    private String otpSecret;

    @Value("${minio.access-key:}")
    private String minioAccessKey;

    @Value("${minio.secret-key:}")
    private String minioSecretKey;

    @Value("${pripeo.api-key:}")
    private String pripeoApiKey;

    @Value("${app.security.insecure-skip-validation:false}")
    private boolean insecureSkip;

    @PostConstruct
    public void validate() {
        if (insecureSkip) {
            log.warn("Validation des secrets désactivée (app.security.insecure-skip-validation=true) — à ne pas utiliser en production.");
            return;
        }

        require("JWT_SECRET (app.jwt.secret)", jwtSecret, 32);
        require("OTP_SECRET (app.otp.secret)", otpSecret, 16);
        require("MINIO_ACCESS_KEY", minioAccessKey, 1);
        require("MINIO_SECRET_KEY", minioSecretKey, 1);

        if (pripeoApiKey == null || pripeoApiKey.isBlank()) {
            log.warn("PRIPEO_API_KEY absent : les paiements seront indisponibles (fournisseurs désactivés).");
        }
    }

    private void require(String nom, String valeur, int longueurMinimale) {
        if (valeur == null || valeur.isBlank()) {
            throw new IllegalStateException(
                    "Secret manquant : " + nom + " doit être fourni par l'environnement "
                            + "(le démarrage est refusé sans secrets).");
        }
        if (valeur.length() < longueurMinimale) {
            throw new IllegalStateException(
                    "Secret trop court : " + nom + " doit faire au moins " + longueurMinimale
                            + " caractères.");
        }
        if (valeur.contains("changeme") || valeur.contains("bidon") || valeur.contains("test-")
                || valeur.contains("localhost")) {
            throw new IllegalStateException(
                    "Secret non sécurisé fourni pour " + nom + " : valeur de démonstration détectée.");
        }
    }
}
