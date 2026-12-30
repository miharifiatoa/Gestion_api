package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.solohotseApi.service.OtpService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Endpoints OTP (connexion par code à usage unique).
 *
 * <p>Flux en 2 étapes :</p>
 * <ol>
 *   <li>{@code POST /api/auth/otp/demande} : envoie un code à l'email fourni
 *       (rate limité, anti-énumération). Retourne toujours {@code 204}.</li>
 *   <li>{@code POST /api/auth/otp/verifier} : vérifie le code et retourne
 *       la même réponse que {@code /api/auth/login} (token JWT + infos acteur).</li>
 * </ol>
 *
 * <p><b>Sécurité :</b></p>
 * <ul>
 *   <li>{@code /demande} ne révèle jamais si l'email existe → 204 systématique</li>
 *   <li>{@code /verifier} retourne {@code 401} en cas de code invalide/expiré</li>
 *   <li>Rate limiting géré côté {@link OtpService}</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/api/auth/otp")
@RequiredArgsConstructor
@Tag(name = "OTP", description = "Connexion par code à usage unique")
public class OtpController {

    private final OtpService otp;

    /* ═══════════════════════════ DTOs ═══════════════════════════ */

    /** Demande d'envoi de code OTP. */
    public record Demande(
            @NotBlank @Email(message = "Email invalide")
            String email,

            @Size(max = 120, message = "Nom trop long (120 caractères max)")
            String nom
    ) {}

    /** Vérification du code OTP. */
    public record Verif(
            @NotBlank @Email(message = "Email invalide")
            String email,

            @NotBlank
            @Pattern(regexp = "\\d{6}", message = "Le code doit contenir 6 chiffres")
            String code
    ) {}

    /* ═══════════════════════════ Étape 1 : demande ═══════════════════════════ */

    /**
     * Envoie un code OTP à l'email fourni.
     *
     * <p><b>Réponse systématique 204 No Content</b> (anti-énumération) :</p>
     * <ul>
     *   <li>Que l'email existe ou non</li>
     *   <li>Que le rate limit soit atteint ou non</li>
     *   <li>Que l'acteur soit un client actif ou non</li>
     * </ul>
     *
     * <p>Si l'acteur n'existe pas, il est <b>créé automatiquement</b> (auto-inscription)
     * lors de la première vérification réussie (voir {@link OtpService#verifier}).</p>
     */
    @PostMapping("/demande")
    @Operation(
            summary = "Demander un code OTP",
            description = "Envoie un code à 6 chiffres par email. Retourne toujours 204 (anti-énumération)."
    )
    public ResponseEntity<Void> demande(
            @Valid @RequestBody Demande r,
            HttpServletRequest req
    ) {
        // Avec server.forward-headers-strategy=framework, req.getRemoteAddr()
        // renvoie l'IP réelle derrière un proxy (Nginx, Cloudflare…)
        String ip = req.getRemoteAddr();

        try {
            otp.demander(r.email(), r.nom(), ip);
        } catch (RuntimeException e) {
            // On ne propage jamais d'erreur (anti-énumération + anti-fuite)
            log.warn("OTP demande : erreur silencieuse pour {} : {}", r.email(), e.getMessage());
        }

        return ResponseEntity.noContent().build();
    }

    /* ═══════════════════════════ Étape 2 : vérification ═══════════════════════════ */

    /**
     * Vérifie le code OTP et retourne la réponse d'authentification.
     *
     * <p>La réponse est <b>identique</b> à {@code POST /api/auth/login} :</p>
     * <pre>
     * {
     *   "token": "eyJ...",
     *   "idActeur": 42,
     *   "nomComplet": "Nouveau Client",
     *   "roleCode": "CLIENT",
     *   "permissions": ["MEDIA_READ", "COMMANDE_READ", ...],
     *   "isFirstLogin": false,
     *   ...
     * }
     * </pre>
     *
     * @return 200 avec le payload auth si le code est valide
     * @return 401 avec un message générique si le code est invalide, expiré ou déjà utilisé
     */
    @PostMapping("/verifier")
    @Operation(
            summary = "Vérifier un code OTP",
            description = "Retourne un token JWT + infos acteur (même format que /api/auth/login)."
    )
    public ResponseEntity<?> verifier(@Valid @RequestBody Verif r) {
        try {
            Map<String, Object> response = otp.verifier(r.email(), r.code());
            return ResponseEntity.ok(response);
        } catch (BadCredentialsException e) {
            // Message volontairement générique (pas de distinction entre
            // "code faux", "code expiré", "code déjà utilisé", "acteur inactif")
            return ResponseEntity
                    .status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Code incorrect ou expiré"));
        }
    }
}