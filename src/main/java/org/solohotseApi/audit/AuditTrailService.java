package org.solohotseApi.audit;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.AuditAction;
import org.solohotseApi.entity.JournalAudit;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Point d'entrée unique. Capture acteur + IP dans le thread de la requête,
 * puis délègue l'écriture à AuditWriter (async, transaction séparée).
 * Les actions métier existantes (TARIF_FIXE, PANIER_AJOUT…) restent possibles via les surcharges String.
 */
@Service
@RequiredArgsConstructor
public class AuditTrailService {
    private final AuditWriter writer;

    // --- acteur déduit du SecurityContext (principal = Long idActeur) ---
    public void log(AuditAction action, String entite, Object idEntite, String details, boolean succes) {
        log(action.name(), entite, idEntite, details, succes);
    }

    public void log(String action, String entite, Object idEntite, String details, boolean succes) {
        Long idActeur = null;
        String nom = null;
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken)) {
            if (a.getPrincipal() instanceof Long id) idActeur = id;
            nom = a.getName();
        }
        log(action, entite, idEntite, idActeur, nom, details, succes);
    }

    /** F-23 : compatibilité des anciens appels métier (succès implicite, IP/UA capturés). */
    public void log(String action, String entite, Object idEntite, String details) {
        log(action, entite, idEntite, details, true);
    }

    // --- acteur explicite (login, reset password : pas encore de SecurityContext) ---
    public void log(AuditAction action, String entite, Object idEntite,
                    Long idActeur, String nomUtilisateur, String details, boolean succes) {
        log(action.name(), entite, idEntite, idActeur, nomUtilisateur, details, succes);
    }

    public void log(String action, String entite, Object idEntite,
                    Long idActeur, String nomUtilisateur, String details, boolean succes) {
        String ip = null, ua = null;
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes sra) {
            HttpServletRequest req = sra.getRequest();
            // X-Forwarded-For brut est falsifiable par le client. Derrière un proxy de confiance,
            // activer server.forward-headers-strategy=framework : getRemoteAddr() renverra alors la vraie IP.
            ip = req.getRemoteAddr();
            ua = req.getHeader("User-Agent");
            if (ua != null && ua.length() > 255) ua = ua.substring(0, 255);
        }
        Long idEntiteLong = null;
        String det = details;
        if (idEntite instanceof Number n) idEntiteLong = n.longValue();
        else if (idEntite != null) det = (details == null ? "" : details + " | ") + "ref=" + idEntite;

        writer.save(JournalAudit.builder()
                .acteur(nomUtilisateur)
                .idActeur(idActeur)
                .action(action)
                .entite(entite)
                .idEntite(idEntiteLong)
                .details(det)
                .adresseIp(ip)
                .userAgent(ua)
                .succes(succes)
                .build());
    }

    /** MediaFichier -> MEDIA_FICHIER (même convention que MEDIA, PANIER, COMMANDE). */
    public static String nomEntite(String simpleName) {
        return simpleName.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toUpperCase();
    }
}