package org.solohotseApi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.solohotseApi.dto.*;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.ActeurAcces;
import org.solohotseApi.entity.PasswordResetToken;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.event.ResetDemandeEvent;
import org.solohotseApi.repository.ActeurAccesRepository;
import org.solohotseApi.repository.ActeurRepository;
import org.solohotseApi.repository.PasswordResetTokenRepository;
import org.solohotseApi.repository.RoleActeurRepository;   // ⬅️ NOUVEAU
import org.solohotseApi.security.AuthResponseFactory;
import org.solohotseApi.service.AccesService;
import org.solohotseApi.service.FirstAdminService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Authentification", description = "Login, init admin-sys, reset password")
public class AuthController {

    private final ActeurRepository acteurRepository;
    private final ActeurAccesRepository acteurAccesRepository;
    private final RoleActeurRepository roleRepo;                // ⬅️ NOUVEAU
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final FirstAdminService firstAdminService;
    private final AuthResponseFactory authFactory;
    private final ApplicationEventPublisher events;
    private final SecureRandom secureRandom = new SecureRandom();
    private final AccesService accesService;
    private final org.solohotseApi.security.LoginAttemptService loginAttempts;
    private final org.solohotseApi.audit.AuditTrailService auditTrail;

    @Value("${app.login.max-attempts:5}")
    private int loginMaxAttempts;

    /** F-08 : plafond d'échecs par IP (indépendant du plafond par compte). */
    @Value("${app.login.max-attempts-ip:20}")
    private int loginMaxAttemptsIp;

    /** Limite de demandes de reset password par acteur et par heure (anti brute-force). */
    @Value("${app.reset.max-requests-per-hour:3}")
    private int resetMaxRequests;

    /**
     * Secret d'environnement requis pour initier le premier admin-sys
     * (POST /api/auth/init) et pour le bootstrap implicite admin/admin lors
     * du login sur une base vide. Sans lui, le bootstrap est refusé (403).
     */
    @Value("${app.bootstrap.secret:}")
    private String bootstrapSecret;

    /** Vérifie que la requête porte le bon secret de bootstrap. */
    private boolean secretBootstrapValide(HttpServletRequest req) {
        if (bootstrapSecret == null || bootstrapSecret.isBlank()) {
            return false;
        }
        String fourni = req.getHeader("X-Bootstrap-Secret");
        return fourni != null && constantTimeEquals(fourni, bootstrapSecret);
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        return java.security.MessageDigest.isEqual(
                a.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                b.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /* ═══════════ HELPERS ═══════════ */

    private static boolean estClient(Acteur a) {
        return a != null && a.getRole() != null
                && "CLIENT".equalsIgnoreCase(a.getRole().getCode());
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

    /**
     * Recharge le rôle avec ses collections (@EntityGraph) pour éviter le LazyInit.
     * Retourne `a.getRole()` si l'id est null, ou null si aucun rôle.
     */
    private RoleActeur reloadRoleWithScopes(Acteur a) {
        if (a == null || a.getRole() == null) return null;
        Long roleId = a.getRole().getIdRoleActeur();
        if (roleId == null) return a.getRole();
        return roleRepo.findByIdWithScopes(roleId).orElse(a.getRole());
    }

    private Map<String, Object> buildPerimetreBrut(Acteur acteur) {
        RoleActeur role = reloadRoleWithScopes(acteur);       // ⬅️ FIX

        Set<Long> programmes = new LinkedHashSet<>();
        Set<Long> localisations = new LinkedHashSet<>();
        Set<Long> groupements = new LinkedHashSet<>();
        Set<Long> niveaux = new LinkedHashSet<>();
        Set<Long> activites = new LinkedHashSet<>();

        // 1) Accès acteur
        for (ActeurAcces aa : acteurAccesRepository.findByActeurIdActeur(acteur.getIdActeur())) {
            switch (aa.getTypeAcces()) {
                case PROGRAMME -> programmes.add(aa.getIdCible());
                case LOCALISATION -> localisations.add(aa.getIdCible());
                case GROUPEMENT -> groupements.add(aa.getIdCible());
                case NIVEAU -> niveaux.add(aa.getIdCible());
                case ACTIVITE -> activites.add(aa.getIdCible());
            }
        }

        // 2) Accès rôle
        if (role != null) {
            if (role.getProgrammeIds() != null) programmes.addAll(role.getProgrammeIds());
            if (role.getLocalisationIds() != null) localisations.addAll(role.getLocalisationIds());
            if (role.getGroupementIds() != null) groupements.addAll(role.getGroupementIds());
            if (role.getNiveauIds() != null) niveaux.addAll(role.getNiveauIds());
        }

        // 3) Global ?
        boolean global = role != null && (
                Boolean.TRUE.equals(role.getAccesGlobal())
                        || "ADMIN-SYS".equalsIgnoreCase(role.getCode())
                        || "ADMIN_SYS".equalsIgnoreCase(role.getCode())
        );

        Map<String, Object> acces = new LinkedHashMap<>();
        acces.put("global", global);
        acces.put("programmes", programmes);
        acces.put("localisations", localisations);
        acces.put("groupements", groupements);
        acces.put("niveaux", niveaux);
        acces.put("activites", activites);
        return acces;
    }

    /* ═══════════ STATUT / INIT ═══════════ */

    @Operation(summary = "Statut d'initialisation")
    @GetMapping("/status")
    public ResponseEntity<?> status() {
        boolean initialized = firstAdminService.isInitialized();
        return ResponseEntity.ok(Map.of(
                "initialized", initialized,
                "message", initialized ? "Système déjà initialisé" : "Système vierge - appelez /api/auth/init"
        ));
    }

    @Operation(summary = "Créer le premier admin-sys (si base vide) - nécessite le secret de bootstrap")
    @PostMapping("/init")
    public ResponseEntity<?> init(HttpServletRequest req) {
        if (!secretBootstrapValide(req)) {
            return ResponseEntity.status(403)
                    .body(Map.of("message", "Bootstrap refusé : secret de bootstrap invalide ou absent"));
        }
        try {
            return ResponseEntity.ok(firstAdminService.initFirstAdmin());
        } catch (RuntimeException e) {
            return ResponseEntity.status(409).body(Map.of("message", e.getMessage()));
        }
    }

    /** IP client (X-Forwarded-For prioritaire, sinon adresse distante). */
    private static String ipClient(HttpServletRequest httpReq) {
        String xff = httpReq.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        String distante = httpReq.getRemoteAddr();
        return (distante == null || distante.isBlank()) ? "inconnue" : distante;
    }

    /* ═══════════ LOGIN ═══════════ */

    @Operation(summary = "Connexion - admin/admin crée le système si vide (nécessite le secret de bootstrap)")
    @PostMapping("/login")
    @Transactional(readOnly = true)
    public ResponseEntity<?> login(@RequestBody LoginRequest req, HttpServletRequest httpReq) {
        if (req.nomUtilisateur() == null || req.motDePasse() == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "nomUtilisateur et motDePasse requis"));
        }

        // Bootstrap implicite sur base vide : protégé par le secret d'environnement.
        if (!firstAdminService.isInitialized()
                && "admin".equals(req.nomUtilisateur())
                && "admin".equals(req.motDePasse())) {
            if (!secretBootstrapValide(httpReq)) {
                return ResponseEntity.status(403)
                        .body(Map.of("message", "Bootstrap refusé : secret de bootstrap invalide ou absent"));
            }
            return ResponseEntity.ok(firstAdminService.initFirstAdmin());
        }

        Acteur acteur = acteurRepository.findByNomUtilisateur(req.nomUtilisateur()).orElse(null);

        // Anti brute-force (F-08) : deux clés indépendantes — le compte ET l'IP.
        // Le verrouillage par IP freine l'énumération de comptes depuis une source.
        String ip = ipClient(httpReq);
        String cle = req.nomUtilisateur();
        String cleIp = "ip:" + ip;
        if (loginAttempts.estVerrouille(cle) || loginAttempts.estVerrouille(cleIp)) {
            return ResponseEntity.status(423).body(Map.of("message", "Compte temporairement verrouillé"));
        }

        boolean ok = acteur != null
                && Boolean.TRUE.equals(acteur.getActif())
                && !estClient(acteur)
                && passwordEncoder.matches(req.motDePasse(), acteur.getMotDePasse());

        if (!ok) {
            log.debug("Login échoué pour '{}' (ip={})", req.nomUtilisateur(), ip);
            // F-08 : chaque échec est tracé (jamais le mot de passe, seulement compte + IP)
            auditTrail.log("LOGIN_ECHEC", "AUTH", acteur == null ? null : acteur.getIdActeur(),
                    "compte=" + req.nomUtilisateur() + ", ip=" + ip, false);
            loginAttempts.echec(cleIp, loginMaxAttemptsIp);
            boolean verrouille = loginAttempts.echec(cle, loginMaxAttempts);
            if (verrouille || loginAttempts.estVerrouille(cleIp)) {
                return ResponseEntity.status(423).body(Map.of("message", "Compte temporairement verrouillé"));
            }
            return ResponseEntity.status(401).body(Map.of("message", "Identifiants invalides"));
        }

        loginAttempts.succes(cle);

        boolean isFirstLogin = "admin".equals(acteur.getNomUtilisateur())
                && passwordEncoder.matches("admin", acteur.getMotDePasse());

        log.info("Login réussi pour '{}' (rôle={})", acteur.getNomUtilisateur(),
                acteur.getRole().getCode());

        Map<String, Object> acces = buildPerimetreBrut(acteur);
        return ResponseEntity.ok(authFactory.of(acteur, isFirstLogin, acces));
    }

    /* ═══════════ ME ═══════════ */

    @Operation(summary = "Renvoyer le profil + permissions + PÉRIMÈTRE BRUT de l'acteur connecté")
    @GetMapping("/me")
    @Transactional(readOnly = true)                              // ⬅️ FIX
    public ResponseEntity<?> me(@AuthenticationPrincipal Long idActeur) {
        if (idActeur == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Non authentifié"));
        }

        return acteurRepository.findById(idActeur).map(a -> {
            RoleActeur role = reloadRoleWithScopes(a);           // ⬅️ FIX
            if (role == null) {
                return ResponseEntity.status(500).body(Map.of("message", "Rôle absent pour l'acteur"));
            }

            Set<String> permissions = role.getPermissions() == null
                    ? Set.of()
                    : role.getPermissions().stream().map(Enum::name).collect(Collectors.toSet());

            Map<String, Object> acces = buildPerimetreBrut(a);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("idActeur", a.getIdActeur());
            body.put("nomUtilisateur", a.getNomUtilisateur());
            body.put("nomComplet", a.getPersonne() != null ? a.getPersonne().getNomComplet() : a.getNomUtilisateur());
            body.put("email", a.getPersonne() != null ? a.getPersonne().getEmail() : "");
            body.put("idRoleActeur", role.getIdRoleActeur());
            body.put("roleCode", role.getCode());
            body.put("role", role.getDesignationRole());
            body.put("permissions", permissions);
            body.put("actif", a.getActif());
            body.put("accesGlobal", acces.get("global"));
            body.put("acces", acces);
            return ResponseEntity.ok(body);
        }).orElseGet(() -> ResponseEntity.status(404).body(Map.of("message", "Acteur introuvable")));
    }

    /* ═══════════ REGISTER ═══════════ */

    @Operation(summary = "Inscription - nécessite système initialisé")
    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody RegisterRequest req) {
        if (!firstAdminService.isInitialized()) {
            return ResponseEntity.status(403)
                    .body(Map.of("message", "Système non initialisé - appelez /api/auth/init d'abord"));
        }
        if (req.nomUtilisateur() == null || req.nomUtilisateur().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "nomUtilisateur requis"));
        }
        if (req.motDePasse() == null || req.motDePasse().length() < 8) {
            return ResponseEntity.badRequest().body(Map.of("message", "Mot de passe trop court (8 caractères min.)"));
        }
        if (acteurRepository.existsByNomUtilisateur(req.nomUtilisateur())) {
            return ResponseEntity.status(409).body(Map.of("message", "Nom d'utilisateur déjà pris"));
        }

        // Construction explicite d'un acteur : aucun champ sensible (idActeur, actif,
        // role, permissions...) n'est pris directement du corps de requête (protection
        // contre l'assignation massive).
        RoleActeur role = roleRepo.findById(req.idRoleActeur())
                .orElseThrow(() -> new RuntimeException("Rôle invalide"));
        Acteur acteur = new Acteur();
        acteur.setNomUtilisateur(req.nomUtilisateur());
        acteur.setMotDePasse(passwordEncoder.encode(req.motDePasse()));
        acteur.setActif(true);
        acteur.setRole(role);
        if (req.idPersonne() != null) {
            org.solohotseApi.entity.Personne p = new org.solohotseApi.entity.Personne();
            p.setIdPersonne(req.idPersonne());
            acteur.setPersonne(p);
        }
        return ResponseEntity.ok(acteurRepository.save(acteur));
    }

    /* ═══════════ PASSWORD RESET ═══════════ */

    @Operation(summary = "Demander un lien de réinitialisation")
    @PostMapping("/forgot-password")
    @Transactional
    public ResponseEntity<?> forgotPassword(@RequestBody ForgotPasswordRequest req) {
        acteurRepository.findByPersonneEmail(req.email())
                .filter(a -> Boolean.TRUE.equals(a.getActif()) && !estClient(a))
                .ifPresent(a -> {
                    // Limitation anti-brute-force : trop de demandes récentes valides → refus.
                    long recents = tokenRepository.countByActeur_IdActeurAndUsedFalseAndExpiryDateAfter(
                            a.getIdActeur(), LocalDateTime.now().minusHours(1));
                    if (recents >= resetMaxRequests) {
                        log.warn("Demande reset password ignorée (trop de demandes) pour acteur #{}", a.getIdActeur());
                        return;
                    }

                    // Les anciens liens deviennent inutilisables : seul le plus
                    // récent reste valable.
                    tokenRepository.invaliderTousNonUtilises(a.getIdActeur());

                    byte[] b = new byte[32];
                    secureRandom.nextBytes(b);
                    String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(b);

                    tokenRepository.save(PasswordResetToken.builder()
                            .token(sha256(raw))
                            .acteur(a)
                            .expiryDate(LocalDateTime.now().plusHours(1))
                            .used(false)
                            .build());

                    events.publishEvent(new ResetDemandeEvent(a.getIdActeur(), raw));

                    log.info("Demande reset password pour acteur #{}", a.getIdActeur());
                });

        return ResponseEntity.ok(Map.of(
                "message", "Si un compte correspond, un email vient d'être envoyé."
        ));
    }

    @Operation(summary = "Réinitialiser le mot de passe")
    @PostMapping("/reset-password")
    @Transactional
    public ResponseEntity<?> resetPassword(@RequestBody ResetPasswordRequest req) {
        if (req.token() == null || req.token().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Token requis"));
        }

        PasswordResetToken reset = tokenRepository
                .findByToken(sha256(req.token()))
                .orElseThrow(() -> new RuntimeException("Token invalide"));

        if (Boolean.TRUE.equals(reset.getUsed())
                || reset.getExpiryDate().isBefore(LocalDateTime.now())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Token expiré ou déjà utilisé"));
        }

        if (req.nouveauMotDePasse() == null || req.nouveauMotDePasse().length() < 8) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Mot de passe trop court (8 caractères min.)"));
        }

        Acteur acteur = reset.getActeur();
        acteur.setMotDePasse(passwordEncoder.encode(req.nouveauMotDePasse()));
        // F-07 : révoque les JWT émis avant la réinitialisation
        acteur.setTokenVersion((acteur.getTokenVersion() == null ? 0 : acteur.getTokenVersion()) + 1);
        acteurRepository.save(acteur);

        // Invalide le token utilisé ET tout autre lien encore valable de cet
        // acteur : une fois le mot de passe changé, aucun ancien lien ne marche.
        tokenRepository.invaliderTousNonUtilises(acteur.getIdActeur());

        log.info("Mot de passe réinitialisé pour acteur #{}", acteur.getIdActeur());

        return ResponseEntity.ok(Map.of("message", "Mot de passe réinitialisé"));
    }
}