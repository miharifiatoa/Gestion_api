package org.solohotseApi.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Bean utilisé dans les expressions SpEL @PreAuthorize.
 * Évite les comparaisons fragiles du type `#idActeur == authentication.principal`.
 */
@Component("accesGuard")
public class AccesGuard {

    /**
     * Vrai si l'utilisateur authentifié est l'acteur ciblé.
     * Suppose que le JWT place l'idActeur dans le principal (Long) — ce qui est
     * le cas dans ton code : @AuthenticationPrincipal Long me.
     */
    public boolean isSelf(Long idActeur, Authentication authentication) {
        if (idActeur == null || authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof Long id) {
            return idActeur.equals(id);
        }
        // Fallback si le principal est un UserDetails : on ne peut pas savoir,
        // donc on refuse par sécurité (mieux vaut un 403 qu'une fuite).
        return false;
    }

    /** Utilitaire statique pour les contrôleurs qui ne peuvent pas utiliser SpEL. */
    public static Long currentActeurId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return null;
        Object p = auth.getPrincipal();
        return p instanceof Long id ? id : null;
    }
}