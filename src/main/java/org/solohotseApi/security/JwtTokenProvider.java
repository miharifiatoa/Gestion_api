package org.solohotseApi.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

@Component
public class JwtTokenProvider {

    private final SecretKey key;
    private final long validityInMs;

    public JwtTokenProvider(@Value("${app.jwt.secret}") String secret,
                            @Value("${app.jwt.expiration-ms:86400000}") long validityInMs) {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            // Un secret court affaiblit la signature : on refuse de demarrer plutot que de le "completer"
            throw new IllegalStateException(
                    "app.jwt.secret doit faire au moins 32 octets (generer avec : openssl rand -base64 48)");
        }
        this.validityInMs = validityInMs;
        this.key = Keys.hmacShaKeyFor(keyBytes);
    }

    /**
     * Genere un JWT avec :
     *  - id           : idActeur
     *  - role         : designationRole (pour l'affichage front)
     *  - roleCode     : code du role (ex. ADMIN, CLIENT) - pour Spring Security
     *  - permissions  : liste des permissions du role
     */
    public String generateToken(Long idActeur, String username, String role, String roleCode, Set<String> permissions) {
        return generateToken(idActeur, username, role, roleCode, permissions, 0);
    }

    /** F-07 : {@code tokenVersion} embarqué (claim tv) pour la révocation au changement de mot de passe. */
    public String generateToken(Long idActeur, String username, String role, String roleCode,
                                Set<String> permissions, int tokenVersion) {
        Date now = new Date();
        JwtBuilder builder = Jwts.builder()
                .subject(username)
                .claim("id", idActeur)
                .claim("role", role)
                .claim("roleCode", roleCode)
                .claim("tv", tokenVersion)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + validityInMs));

        if (permissions != null && !permissions.isEmpty()) {
            builder.claim("permissions", new ArrayList<>(permissions));
        } else {
            builder.claim("permissions", List.of());
        }
        return builder.signWith(key).compact();
    }

    /** Surcharge de compatibilite (sans permissions) - utile pour les tests uniquement. */
    public String generateToken(Long idActeur, String username, String role) {
        return generateToken(idActeur, username, role, null, Set.of());
    }

    /** Lit et verifie le jeton une seule fois (signature + expiration). Leve JwtException si invalide. */
    public Claims claims(String token) {
        return parse(token).getPayload();
    }

    public String getUsername(String token) { return claims(token).getSubject(); }
    public String getRole(String token) { return claims(token).get("role", String.class); }
    public String getRoleCode(String token) { return claims(token).get("roleCode", String.class); }

    public Long getIdActeur(String token) {
        Number n = claims(token).get("id", Number.class);
        return n != null ? n.longValue() : null;
    }

    public Set<String> getPermissions(String token) {
        Object raw = claims(token).get("permissions");
        if (raw instanceof Collection<?> col) {
            return col.stream().filter(Objects::nonNull).map(Object::toString).collect(Collectors.toSet());
        }
        return Set.of();
    }

    public boolean validate(String token) {
        try {
            parse(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private Jws<Claims> parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token);
    }
}