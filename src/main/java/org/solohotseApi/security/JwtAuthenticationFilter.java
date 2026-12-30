package org.solohotseApi.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider tokenProvider;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String header = request.getHeader("Authorization");

        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            if (tokenProvider.validate(token)) {
                String username  = tokenProvider.getUsername(token);
                Long idActeur    = tokenProvider.getIdActeur(token);
                String roleCode  = tokenProvider.getRoleCode(token);
                var permissions  = tokenProvider.getPermissions(token);

                List<SimpleGrantedAuthority> authorities = new ArrayList<>();

                // 1. Permissions granulaires (ex. MEDIA_WRITE, COMMANDE_READ…)
                if (permissions != null) {
                    permissions.forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));
                }

                // 2. Code du rôle : on ajoute les DEUX variantes
                //    - "CLIENT"       → utilisé par Roles.isClient et hasAuthority("CLIENT")
                //    - "ROLE_CLIENT"  → convention Spring (hasRole("CLIENT"))
                if (roleCode != null && !roleCode.isBlank()) {
                    String code = roleCode.trim().toUpperCase();
                    authorities.add(new SimpleGrantedAuthority(code));         // ⬅️ AJOUT
                    if (!code.startsWith("ROLE_")) {
                        authorities.add(new SimpleGrantedAuthority("ROLE_" + code));
                    }
                }

                // Principal = idActeur (utilisable via @AuthenticationPrincipal Long)
                var auth = new UsernamePasswordAuthenticationToken(idActeur, null, authorities);
                auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(auth);

                // Conserve le username pour les logs/debug
                request.setAttribute("jwt.username", username);
            }
        }
        filterChain.doFilter(request, response);
    }
}