package org.solohotseApi.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class CurrentActeur {
    private CurrentActeur() {}

    /** idActeur (Long) posé comme principal par JwtAuthenticationFilter. null si anonyme. */
    public static Long id() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null || !a.isAuthenticated()) return null;
        Object principal = a.getPrincipal();
        if (principal instanceof Long id) return id;
        if (principal instanceof String s && !"anonymousUser".equals(s)) {
            try { return Long.parseLong(s); } catch (NumberFormatException ignored) {}
        }
        return null;
    }

    public static Long requireId() {
        Long id = id();
        if (id == null) throw new SecurityException("Authentification requise");
        return id;
    }

    public static boolean isAuthenticated() { return id() != null; }
}