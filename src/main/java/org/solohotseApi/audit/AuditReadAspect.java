package org.solohotseApi.audit;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.solohotseApi.entity.AuditAction;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * READ : JPA ne notifie pas les lectures proprement (@PostLoad = trop bruyant),
 * donc on journalise chaque GET de controller qui a réussi.
 * Nécessite : spring-boot-starter-aop
 */
@Aspect
@Component
@RequiredArgsConstructor
public class AuditReadAspect {
    private final AuditTrailService auditService;

    @AfterReturning("within(org.solohotseApi.controller..*)"
            + " && @annotation(org.springframework.web.bind.annotation.GetMapping)"
            + " && !within(org.solohotseApi.controller.AuthController)"
            + " && !within(org.solohotseApi.controller.NotificationController)"
            + " && !within(org.solohotseApi.controller.AuditController)")
    public void tracerLecture(JoinPoint jp) {
        String ressource = jp.getSignature().getDeclaringType().getSimpleName().replace("Controller", "");
        String uri = null;
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes sra) {
            HttpServletRequest req = sra.getRequest();
            uri = req.getRequestURI() + (req.getQueryString() != null ? "?" + req.getQueryString() : "");
        }
        auditService.log(AuditAction.READ, AuditTrailService.nomEntite(ressource), null, uri, true);
    }
}