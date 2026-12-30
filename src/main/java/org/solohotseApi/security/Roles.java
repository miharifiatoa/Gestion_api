package org.solohotseApi.security;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Helpers pour identifier le rôle d'un utilisateur connecté.
 * Utilisé dans les services et les contrôleurs pour distinguer
 * les clients (acheteurs) des staffs (admins/acteurs).
 */
public final class Roles {

    private Roles() {
        throw new UnsupportedOperationException("Classe utilitaire");
    }

    /**
     * True si l'utilisateur authentifié possède le rôle CLIENT
     * (avec ou sans préfixe {@code ROLE_}).
     */
    public static boolean isClient(Authentication a) {
        if (a == null) return false;
        return a.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(s -> s.equalsIgnoreCase("CLIENT")
                        || s.equalsIgnoreCase("ROLE_CLIENT"));
    }

    /**
     * True si l'utilisateur est authentifié et n'est PAS un client
     * (donc un staff : admin, acteur, etc.).
     */
    public static boolean isStaff() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a != null
                && a.isAuthenticated()
                && !(a instanceof AnonymousAuthenticationToken)
                && !isClient(a);
    }

    /** True si un staff est authentifié (raccourci). */
    public static boolean isStaff(Authentication a) {
        return a != null
                && a.isAuthenticated()
                && !(a instanceof AnonymousAuthenticationToken)
                && !isClient(a);
    }
}