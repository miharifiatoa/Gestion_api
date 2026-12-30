package org.solohotseApi;

import org.junit.jupiter.api.BeforeEach;
import org.solohotseApi.audit.AuditTrailService;
import org.solohotseApi.repository.ActeurRepository;
import org.solohotseApi.security.JwtTokenProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;

/**
 * Base des tests de sécurité au niveau HTTP (MockMvc).
 *
 * <p>Les classes de test ajoutent {@code @WebMvcTest(controllers = …)} pour
 * charger la couche web, et héritent de {@link SecurityWebTest} qui importe la
 * vraie {@code SecurityConfig} + le vrai filtre JWT. Les beans de service sont
 * remplacés par des mocks (seule la couche web est chargée).</p>
 */
@SecurityWebTest
public abstract class BaseWebSecurityTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JwtTokenProvider jwt;

    /** SecurityConfig dépend de AuditTrailService (dans le handler d'accès refusé). */
    @MockBean
    protected AuditTrailService auditTrailService;

    /** Le filtre JWT recharge l'acteur en base : il a besoin du repository. */
    @MockBean
    protected ActeurRepository acteurRepository;

    @BeforeEach
    void resetAudit() {
        // pas de comportement particulier attendu du mock d'audit
    }

    /** Jeton Bearer pour un staff (rôle STAFF, permissions données). */
    protected String bearerStaff(String roleCode, Set<String> permissions) {
        return "Bearer " + jwt.generateToken(1L, "staff", "Staff", roleCode, permissions);
    }

    protected String bearerStaff() {
        return bearerStaff("STAFF", Set.of("ALL"));
    }

    /** Jeton Bearer pour un client. */
    protected String bearerClient() {
        return "Bearer " + jwt.generateToken(2L, "client", "Client", "CLIENT",
                Set.of("MEDIA_READ", "TARIF_READ", "COMMANDE_READ", "NOTIFICATION_READ", "LICENCE_READ"));
    }
}
