package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.solohotseApi.dto.PerimetreDto;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.OtpConnexion;
import org.solohotseApi.entity.Personne;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.ActeurRepository;
import org.solohotseApi.repository.OtpRepository;
import org.solohotseApi.repository.RoleActeurRepository;
import org.solohotseApi.security.AuthResponseFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OtpService {

    private static final SecureRandom RNG = new SecureRandom();

    private final OtpRepository repo;
    private final ActeurRepository acteurs;
    private final RoleActeurRepository roles;
    private final PasswordEncoder encoder;
    private final MailService mail;
    private final AuthResponseFactory authFactory;
    private final AccesService accesService;

    @Value("${app.otp.secret}")
    private String secret;

    /* ═══════════════════════════ Helpers ═══════════════════════════ */

    private static boolean estClient(Acteur a) {
        return a != null && a.getRole() != null
                && "CLIENT".equalsIgnoreCase(a.getRole().getCode());
    }

    private String h(String s) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC indisponible", e);
        }
    }

    /* ═══════════════════════════ Demande ═══════════════════════════ */

    @Transactional
    public void demander(String brut, String nom, String ip) {
        String email = brut.trim().toLowerCase(Locale.ROOT);
        LocalDateTime depuis = LocalDateTime.now().minusMinutes(15);
        String ipH = h("ip:" + (ip == null ? "unknown" : ip));

        // Rate limiting silencieux (anti-énumération)
        if (repo.countByEmailAndCreeLeAfter(email, depuis) >= 3
                || repo.countByIpHashAndCreeLeAfter(ipH, depuis) >= 10) {
            log.debug("OTP : rate limit atteint pour {}", email);
            return;
        }

        Optional<Acteur> existant = acteurs.findByEmailIgnoreCase(email);
        if (existant.isPresent()) {
            Acteur a = existant.get();
            if (!estClient(a) || !Boolean.TRUE.equals(a.getActif())) {
                log.debug("OTP : acteur non éligible pour {}", email);
                return;
            }
        }

        String code = "%06d".formatted(RNG.nextInt(1_000_000));
        String nomClean = nom == null || nom.isBlank()
                ? null
                : nom.trim().substring(0, Math.min(nom.trim().length(), 120));

        repo.save(OtpConnexion.builder()
                .email(email)
                .nom(nomClean)
                .codeHash(h(email + ":" + code))
                .ipHash(ipH)
                .expireLe(LocalDateTime.now().plusMinutes(10))
                .build());

        String affiche = existant
                .map(a -> a.getPersonne() != null
                        ? a.getPersonne().getNomComplet()
                        : a.getNomUtilisateur())
                .orElse(nomClean);

        mail.envoyerAsync(email,
                "Votre code SOLOHOTSE : " + code,
                EmailTemplates.code(affiche, code));

        log.info("OTP généré pour {} (expire dans 10 min)", email);
    }

    /* ═══════════════════════════ Vérification ═══════════════════════════ */

    /**
     * ⚠️ CHANGE : le service retourne la Map<String,Object> (token + profil + acces),
     * et NON un ResponseEntity. La couche controller emballe en ResponseEntity.
     */
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public Map<String, Object> verifier(String brut, String code) {
        String email = brut.trim().toLowerCase(Locale.ROOT);

        OtpConnexion otp = repo
                .findFirstByEmailAndUtiliseFalseAndExpireLeAfterOrderByCreeLeDesc(email, LocalDateTime.now())
                .orElseThrow(() -> new BadCredentialsException("Code incorrect ou expiré"));

        // Incrémente AVANT la comparaison pour compter les mauvaises tentatives
        // Incrémente AVANT la comparaison pour compter les mauvaises tentatives
        int tentative = otp.getTentatives() + 1;
        otp.setTentatives(tentative);

        if (tentative > OtpConnexion.MAX_TENTATIVES) {
            // Verrouillage définitif
            otp.setUtilise(true);
            repo.save(otp);
            log.warn("OTP verrouillé pour {} (trop de tentatives)", email);
            throw new BadCredentialsException("Code incorrect ou expiré");
        }

        boolean ok = MessageDigest.isEqual(
                h(email + ":" + code).getBytes(StandardCharsets.UTF_8),
                otp.getCodeHash().getBytes(StandardCharsets.UTF_8));

        if (!ok) {
            repo.save(otp);
            log.warn("OTP échec pour {} (tentative {}/{})",
                    email, tentative, OtpConnexion.MAX_TENTATIVES);
            throw new BadCredentialsException("Code incorrect ou expiré");
        }

        otp.setUtilise(true);
        repo.save(otp);

        Acteur a = acteurs.findByEmailIgnoreCase(email)
                .orElseGet(() -> creerClient(email, otp.getNom()));

        if (!estClient(a) || !Boolean.TRUE.equals(a.getActif())) {
            log.warn("OTP : acteur non éligible après vérification pour {}", email);
            throw new BadCredentialsException("Code incorrect ou expiré");
        }

        // ⚠️ BUG précédent : `isFirstLogin` n'existait pas dans ce scope.
        // Ici on considère qu'un client OTP n'est jamais "first login" (pas de mdp à changer).
        boolean isFirstLogin = false;

        log.info("OTP : connexion réussie pour {}", email);
        PerimetreDto p = accesService.resolveEffectif(a.getIdActeur());
        return authFactory.of(a, isFirstLogin, p);
    }

    /* ═══════════════════════════ Création auto du client ═══════════════════════════ */

    @Transactional
    protected Acteur creerClient(String email, String nom) {
        RoleActeur role = roles.findByCodeIgnoreCase("CLIENT")
                .orElseThrow(() -> new IllegalStateException("Rôle CLIENT non initialisé"));

        String localPart = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
        String nomComplet = nom != null && !nom.isBlank() ? nom.trim() : localPart;

        Personne p = Personne.builder()
                .email(email)
                .nomComplet(nomComplet)
                .build();

        return acteurs.save(Acteur.builder()
                .nomUtilisateur(email)
                .motDePasse(encoder.encode(UUID.randomUUID().toString()))
                .actif(true)
                .role(role)
                .personne(p)
                .build());
    }
}