package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.solohotseApi.entity.OtpConnexion;
import org.solohotseApi.repository.OtpRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class OtpConnexionService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final OtpRepository otpRepo;
    private final EmailService emailService;

    /**
     * Demande un nouveau code OTP pour cet email.
     * Applique le rate limiting par email et IP, révoque les codes précédents.
     *
     * @return le code en clair (à envoyer par email, jamais retourné à l'API)
     */
    @Transactional
    public String demander(String email, String nom, String ip) {
        LocalDateTime ilYa1h = LocalDateTime.now().minusHours(1);

        // 1. Rate limiting
        if (otpRepo.countByEmailAndCreeLeAfter(email, ilYa1h) >= OtpConnexion.MAX_DEMANDES_PAR_EMAIL) {
            throw new IllegalStateException("Trop de demandes pour cet email. Réessayez dans 1h.");
        }
        String ipHash = sha256(ip == null ? "unknown" : ip);
        if (otpRepo.countByIpHashAndCreeLeAfter(ipHash, ilYa1h) >= OtpConnexion.MAX_DEMANDES_PAR_IP) {
            throw new IllegalStateException("Trop de demandes depuis cette IP. Réessayez dans 1h.");
        }

        // 2. Révoquer les codes précédents
        otpRepo.revoquerActifsParEmail(email, LocalDateTime.now());

        // 3. Générer le code
        String code = genererCode();
        String codeHash = sha256(code);

        // 4. Persister
        OtpConnexion otp = OtpConnexion.builder()
                .email(email)
                .nom(nom)
                .codeHash(codeHash)
                .ipHash(ipHash)
                .creeLe(LocalDateTime.now())
                .expireLe(LocalDateTime.now().plus(OtpConnexion.DUREE_VALIDITE))
                .tentatives(0)
                .utilise(false)
                .build();
        otpRepo.save(otp);

        // 5. Envoyer par email
        emailService.envoyerOtp(email, nom, code);

        log.info("OTP généré pour {} (expire dans {}s)", email, OtpConnexion.DUREE_VALIDITE.getSeconds());
        return code;
    }

    /**
     * Vérifie un code OTP.
     *
     * @return true si valide (le code est alors consommé)
     */
    @Transactional
    public boolean verifier(String email, String code) {
        Optional<OtpConnexion> opt = otpRepo
                .findFirstByEmailAndUtiliseFalseAndExpireLeAfterOrderByCreeLeDesc(email, LocalDateTime.now());

        if (opt.isEmpty()) {
            log.debug("OTP : aucun code actif pour {}", email);
            return false;
        }

        OtpConnexion otp = opt.get();

        if (!otp.estValide()) {
            log.debug("OTP : code verrouillé ou expiré pour {}", email);
            return false;
        }

        String hash = sha256(code);
        if (!hash.equals(otp.getCodeHash())) {
            otp.incrementerTentatives();
            otpRepo.save(otp);
            log.debug("OTP : code incorrect pour {} (tentative {})", email, otp.getTentatives());
            return false;
        }

        // Succès → consommer le code
        otp.marquerUtilise();
        otpRepo.save(otp);
        log.info("OTP : connexion réussie pour {}", email);
        return true;
    }

    /** Nettoyage automatique (1×/jour). */
    @Scheduled(cron = "0 0 3 * * *")   // 3h du matin
    @Transactional
    public void nettoyer() {
        int n = otpRepo.supprimerExpiresAvant(LocalDateTime.now().minusDays(1));
        if (n > 0) log.info("OTP : {} code(s) expiré(s) supprimé(s)", n);
    }

    /* ═══════════════════════════ Helpers ═══════════════════════════ */

    private static String genererCode() {
        int code = 100_000 + RANDOM.nextInt(900_000);   // 6 chiffres
        return String.valueOf(code);
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}