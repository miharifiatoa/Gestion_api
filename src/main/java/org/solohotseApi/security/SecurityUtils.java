package org.solohotseApi.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityUtils {
    private SecurityUtils() {}
    public static String currentUsername() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return (a != null && a.isAuthenticated() && !"anonymousUser".equals(a.getName())) ? a.getName() : null;
    }
    public static String requireUsername() {
        String u = currentUsername();
        if (u == null) throw new SecurityException("Authentification requise");
        return u;
    }
}