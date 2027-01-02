package org.solohotseApi.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.ActeurRepository;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Filtre d'authentification JWT.
 *
 * <p>Contrairement à une version antérieure qui se fiait uniquement aux
 * claims du jeton, ce filtre recharge l'acteur en base à chaque requête pour :</p>
 * <ul>
 *   <li>refuser l'accès si le compte est désactivé ({@code actif = false}) ;</li>
 *   <li>reconstruire les autorités <em>actuelles</em> à partir du rôle en base,
 *        afin qu'une modification de permissions ou de rôle s'applique
 *        immédiatement (le jeton devient une simple clé, pas une source de droits).</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider tokenProvider;
    private final ActeurRepository acteurRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String header = request.getHeader("Authorization");

        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            if (tokenProvider.validate(token)) {
                String username = tokenProvider.getUsername(token);
                Long idActeur = tokenProvider.getIdActeur(token);

                // Rechargement de l'acteur + vérification actif + reconstruction
                // des autorités à partir du rôle courant.
                Acteur acteur = (idActeur == null)
                        ? null
                        : acteurRepository.findByIdWithRoleAndPersonne(idActeur).orElse(null);

                // F-07 : un jeton émis AVANT le dernier changement de mot de passe
                // (claim tv antérieur à tokenVersion) est révoqué.
                boolean versionCourante = true;
                if (acteur != null) {
                    Number tv = tokenProvider.claims(token).get("tv", Number.class);
                    long versionJeton = tv == null ? 0L : tv.longValue();
                    long versionActeur = acteur.getTokenVersion() == null ? 0L : acteur.getTokenVersion();
                    versionCourante = versionJeton == versionActeur;
                }

                if (acteur != null && Boolean.TRUE.equals(acteur.getActif()) && versionCourante) {
                    List<SimpleGrantedAuthority> authorities = new ArrayList<>();

                    RoleActeur role = acteur.getRole();
                    if (role != null) {
                        // 1. Permissions granulaires du rôle (actuelles)
                        Set<RoleActeur.Permission> perms = role.getPermissions();
                        if (perms != null) {
                            perms.stream()
                                    .map(Enum::name)
                                    .forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));
                        }
                        // 2. Code du rôle : deux variantes (code brut + ROLE_ préfixé)
                        if (role.getCode() != null && !role.getCode().isBlank()) {
                            String code = role.getCode().trim().toUpperCase();
                            authorities.add(new SimpleGrantedAuthority(code));
                            if (!code.startsWith("ROLE_")) {
                                authorities.add(new SimpleGrantedAuthority("ROLE_" + code));
                            }
                        }
                    }

                    var auth = new UsernamePasswordAuthenticationToken(acteur.getIdActeur(), null, authorities);
                    auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(auth);

                    // Conserve le username pour les logs/debug
                    request.setAttribute("jwt.username", username);
                }
                // Sinon (acteur absent / désactivé / jeton invalide) : pas d'authentification,
                // la requête reste anonyme et sera refusée par la chaîne de sécurité.
            }
        }
        filterChain.doFilter(request, response);
    }
}
