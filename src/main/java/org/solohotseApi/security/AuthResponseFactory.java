package org.solohotseApi.security;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.dto.PerimetreDto;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.RoleActeur;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Factory qui construit la réponse JSON d'authentification, partagée entre :
 * <ul>
 *   <li>le login classique ({@code POST /api/auth/login})</li>
 *   <li>la connexion par OTP ({@code POST /api/auth/otp/verifier})</li>
 *   <li>le endpoint {@code GET /api/auth/me}</li>
 * </ul>
 *
 * <p>Deux surcharges :</p>
 * <ul>
 *   <li>{@link #of(Acteur, boolean, PerimetreDto)} — pour OTP et anciens appels
 *       (utilise {@code resolveEffectif} qui peut étendre les niveaux).</li>
 *   <li>{@link #of(Acteur, boolean, Map)} — pour login/me avec périmètre BRUT
 *       (pas d'expansion, calculé directement depuis {@code ActeurAccesRepository}).</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class AuthResponseFactory {

    private final JwtTokenProvider jwt;

    /**
     * Surcharge historique : prend un {@link PerimetreDto}.
     * Garde la compatibilité avec {@code OtpService} et autres appelants existants.
     */
    public Map<String, Object> of(Acteur a, boolean firstLogin, PerimetreDto perimetre) {
        Map<String, Object> accesMap = new LinkedHashMap<>();
        accesMap.put("global", perimetre.global());
        accesMap.put("programmes", perimetre.programmes());
        accesMap.put("localisations", perimetre.localisations());
        accesMap.put("groupements", perimetre.groupements());
        accesMap.put("niveaux", perimetre.niveaux());
        accesMap.put("activites", perimetre.activites());
        return buildResponse(a, firstLogin, accesMap);
    }

    /**
     * Surcharge « périmètre brut » : prend directement la Map construite par
     * {@code AuthController.buildPerimetreBrut(Acteur)} (ou équivalent).
     * Recommandée pour {@code /auth/login} et {@code /auth/me} — pas d'expansion.
     */
    public Map<String, Object> of(Acteur a, boolean firstLogin, Map<String, Object> accesMap) {
        return buildResponse(a, firstLogin, accesMap);
    }

    /* ═══════════ Implémentation commune ═══════════ */

    private Map<String, Object> buildResponse(Acteur a, boolean firstLogin, Map<String, Object> accesMap) {
        RoleActeur role = a.getRole();

        Set<String> perms = role.getPermissions() == null
                ? Set.of()
                : role.getPermissions().stream().map(Enum::name).collect(Collectors.toSet());

        String token = jwt.generateToken(
                a.getIdActeur(),
                a.getNomUtilisateur(),
                role.getDesignationRole(),
                role.getCode(),
                perms,
                a.getTokenVersion() == null ? 0 : a.getTokenVersion()
        );

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("token", token);
        r.put("idActeur", a.getIdActeur());
        r.put("nomUtilisateur", a.getNomUtilisateur());
        r.put("idPersonne", a.getPersonne() != null ? a.getPersonne().getIdPersonne() : null);
        r.put("nomComplet", a.getPersonne() != null ? a.getPersonne().getNomComplet() : a.getNomUtilisateur());
        r.put("email", a.getPersonne() != null ? a.getPersonne().getEmail() : null);
        r.put("avatar", null);
        r.put("idRoleActeur", role.getIdRoleActeur());
        r.put("roleCode", role.getCode());
        r.put("role", role.getDesignationRole());
        r.put("permissions", perms);
        r.put("accesGlobal", Boolean.TRUE.equals(role.getAccesGlobal()));
        r.put("isFirstLogin", firstLogin);
        r.put("acces", accesMap);
        return r;
    }
}