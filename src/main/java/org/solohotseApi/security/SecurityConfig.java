package org.solohotseApi.security;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.audit.AuditTrailService;
import org.solohotseApi.entity.AuditAction;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtFilter;
    private final AuditTrailService auditService;

    @Value("${app.cors.allowed-origins:http://localhost:5173,http://localhost:3000,http://localhost:8443}")
    private String[] allowedOrigins;

    @Value("${app.swagger.public:false}")
    private boolean swaggerPublic;

    /* ═══════════════════════════ STAFF_ONLY ═══════════════════════════ */

    /** Autorise uniquement les staffs (authentifiés ET pas CLIENT). */
    private static final AuthorizationManager<RequestAuthorizationContext> STAFF_ONLY =
            (supplier, ctx) -> new AuthorizationDecision(Roles.isStaff());

    /* ═══════════════════════════ Chain ═══════════════════════════ */

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> {
                            res.setStatus(401);
                            res.setContentType("application/json;charset=UTF-8");
                            res.getWriter().write("{\"message\":\"Non authentifié\"}");
                        })
                        .accessDeniedHandler((req, res, ex) -> {
                            auditService.log(AuditAction.ACCES_REFUSE, "HTTP", null,
                                    req.getMethod() + " " + req.getRequestURI(), false);
                            res.setStatus(403);
                            res.setContentType("application/json;charset=UTF-8");
                            res.getWriter().write("{\"message\":\"Accès refusé\"}");
                        }))
                .authorizeHttpRequests(auth -> {

                    /* ═══════════════════════════════════════════════════
                       PUBLIC (sans authentification)
                       ═══════════════════════════════════════════════════ */
                    auth.requestMatchers(
                            "/error",
                            "/api/auth/status",
                            "/api/auth/init",
                            "/api/auth/login",
                            "/api/auth/register",
                            "/api/auth/forgot-password",
                            "/api/auth/reset-password",
                            "/api/auth/otp/demande",
                            "/api/auth/otp/verifier",
                            "/api/search/medias",
                            "/api/licences",
                            "/api/licences/*"
                    ).permitAll();

                    // URLs signées MinIO (GET seulement) — /liens requiert désormais une authentification
                    auth.requestMatchers(HttpMethod.GET,
                            "/api/media/*/url"
                    ).permitAll();

                    // Swagger conditionnel
                    if (swaggerPublic) {
                        auth.requestMatchers(
                                "/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml",
                                "/swagger-ui/**", "/swagger-ui.html",
                                "/swagger-resources/**", "/webjars/**"
                        ).permitAll();
                    }

                    auth.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll();

                    /* ═══════════════════════════════════════════════════
                       BOUTIQUE : CLIENTS + PERSONNEL
                       ═══════════════════════════════════════════════════ */
                    // Confirmation de paiement (staff avec PAIEMENT_WRITE)
                    auth.requestMatchers(HttpMethod.POST, "/api/commandes/*/paiement")
                            .hasAnyAuthority("PAIEMENT_WRITE", "ALL");

                    // Liste des paiements (staff en lecture)
                    auth.requestMatchers(HttpMethod.GET, "/api/paiements")
                            .hasAnyAuthority("PAIEMENT_WRITE", "COMMANDE_READ", "ALL");

                    // Remboursement
                    auth.requestMatchers(HttpMethod.POST, "/api/paiements/*/rembourser")
                            .hasAnyAuthority("PAIEMENT_WRITE", "ALL");

                    // Panier, commandes, paiements, téléchargements, notifications, me
                    auth.requestMatchers(
                            "/api/panier/**",
                            "/api/commandes/**",
                            "/api/paiements/**",
                            "/api/telechargements/**",
                            "/api/auth/me",
                            "/api/notifications/**"
                    ).authenticated();

                    /* ═══════════════════════════════════════════════════
                       AUTH — création de compte (staff only)
                       ═══════════════════════════════════════════════════ */
                    auth.requestMatchers("/api/auth/register")
                            .hasAnyAuthority("ACTEUR_WRITE", "ALL");

                    /* ═══════════════════════════════════════════════════
                       ACCÈS ACTEUR (périmètre) — avant la règle générique
                       /api/acteurs/** : un acteur peut consulter SON propre
                       périmètre (self vérifié par @PreAuthorize/@accesGuard),
                       même client. Les écritures restent au personnel.
                       ═══════════════════════════════════════════════════ */
                    auth.requestMatchers(HttpMethod.GET,
                            "/api/acteurs/*/acces", "/api/acteurs/*/acces/**")
                            .authenticated();
                    auth.requestMatchers("/api/acteurs/*/acces", "/api/acteurs/*/acces/**")
                            .hasAnyAuthority("ACTEUR_WRITE", "ALL");

                    /* ═══════════════════════════════════════════════════
                       PERSONNEL uniquement — ACTEURS
                       ═══════════════════════════════════════════════════ */
                    auth.requestMatchers(HttpMethod.GET, "/api/acteurs/**").access(STAFF_ONLY);
                    auth.requestMatchers("/api/acteurs/**").hasAnyAuthority("ACTEUR_WRITE", "ALL");

                    /* ═══════════════════════════════════════════════════
                       PERSONNEL uniquement — RÔLES
                       ═══════════════════════════════════════════════════ */
                    auth.requestMatchers(HttpMethod.GET, "/api/role-acteurs/**").access(STAFF_ONLY);
                    auth.requestMatchers("/api/role-acteurs/**").hasAnyAuthority("ROLE_WRITE", "ALL");

                    /* ═══════════════════════════════════════════════════
                       PERSONNEL uniquement — MÉDIAS
                       ═══════════════════════════════════════════════════ */
                    // Dépôt (upload + confirmation + liens)
                    auth.requestMatchers(HttpMethod.POST, "/api/media/uploads")
                            .hasAnyAuthority("MEDIA_DEPOSER", "MEDIA_WRITE", "ALL");
                    auth.requestMatchers(HttpMethod.POST, "/api/media/*/confirm")
                            .hasAnyAuthority("MEDIA_DEPOSER", "MEDIA_WRITE", "ALL");
                    auth.requestMatchers(HttpMethod.POST, "/api/media/*/liens")
                            .hasAnyAuthority("MEDIA_DEPOSER", "MEDIA_WRITE", "ALL");

                    // Édition / suppression
                    auth.requestMatchers(HttpMethod.PATCH, "/api/media/*")
                            .hasAnyAuthority("MEDIA_DEPOSER", "MEDIA_WRITE", "MEDIA_PUBLIER", "ALL");
                    auth.requestMatchers(HttpMethod.DELETE, "/api/media/*")
                            .hasAnyAuthority("MEDIA_SUPPRIMER", "MEDIA_WRITE", "ALL");

                    // Lecture média = staff only (client n'a pas besoin d'accéder aux métadonnées internes)
                    auth.requestMatchers(HttpMethod.GET, "/api/media/**").access(STAFF_ONLY);

                    // Admin média (publication, rejet, tarifs)
                    auth.requestMatchers("/api/admin/media/**")
                            .hasAnyAuthority("MEDIA_PUBLIER", "MEDIA_WRITE", "ALL");
                    auth.requestMatchers("/api/media/*/valider", "/api/media/*/rejeter")
                            .hasAnyAuthority("MEDIA_PUBLIER", "MEDIA_WRITE", "ALL");
                    auth.requestMatchers("/api/media/*/tarif/**", "/api/tarifs-base/**")
                            .hasAnyAuthority("TARIF_WRITE", "TARIF_READ", "ALL");

                    /* ═══════════════════════════════════════════════════
                       PERSONNEL uniquement — AUDIT
                       ═══════════════════════════════════════════════════ */
                    auth.requestMatchers("/api/audit/**", "/api/journal-audit/**")
                            .hasAnyAuthority("AUDIT_READ", "ALL");

                    /* ═══════════════════════════════════════════════════
                       PERSONNEL uniquement — TERRAIN
                       ═══════════════════════════════════════════════════ */
                    auth.requestMatchers(
                            "/api/programmes/**",
                            "/api/activites/**",
                            "/api/beneficiaires/**",
                            "/api/groupements/**",
                            "/api/localisations/**",
                            "/api/niveaux/**",
                            "/api/attributs/**",
                            "/api/valeurs/**",
                            "/api/personnes/**",
                            "/api/media-series/**",
                            "/api/media-taxons/**",
                            "/api/media/classifications/**"
                    ).access(STAFF_ONLY);

                    /* ═══════════════════════════════════════════════════
                       PAR DÉFAUT : refusé aux clients
                       ═══════════════════════════════════════════════════ */
                    auth.anyRequest().access(STAFF_ONLY);
                })
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /* ═══════════════════════════ Beans ═══════════════════════════ */

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(allowedOrigins));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS"));
        // ⬇️ Idempotency-Key ajouté : sans lui, le navigateur bloque l'appel de paiement
        //    en preflight CORS avant même d'atteindre le serveur.
        config.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type",
                "Accept",
                "Accept-Language",
                "Origin",
                "X-Requested-With",
                "Access-Control-Request-Method",
                "Access-Control-Request-Headers",
                "Idempotency-Key",
                "X-Correlation-Id"
        ));
        config.setExposedHeaders(List.of(
                "Authorization",
                "Content-Disposition",
                "ETag",
                "Location",
                "X-Total-Count"
        ));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}