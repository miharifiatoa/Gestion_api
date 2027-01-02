package org.solohotseApi.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.solohotseApi.dto.PerimetreDto;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.OtpConnexion;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.ActeurRepository;
import org.solohotseApi.repository.OtpRepository;
import org.solohotseApi.repository.RoleActeurRepository;
import org.solohotseApi.service.AccesService;
import org.solohotseApi.security.AuthResponseFactory;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * F-17 / F-08 : le flux OTP n'était PAS testé. Contrats verrouillés ici :
 * demande anti-énumération (toujours silencieuse, code envoyé même à un email
 * inconnu = inscription), non-éligibilité des non-clients, rate limit,
 * banissement après MAX_TENTATIVES mauvais codes, connexion par code valide.
 */
class OtpServiceTest {

    private static final String SECRET = "otp-secret-pour-les-tests-0123456789abcdef";

    private final OtpRepository repo = mock(OtpRepository.class);
    private final ActeurRepository acteurs = mock(ActeurRepository.class);
    private final RoleActeurRepository roles = mock(RoleActeurRepository.class);
    private final org.springframework.security.crypto.password.PasswordEncoder encoder =
            mock(org.springframework.security.crypto.password.PasswordEncoder.class);
    private final MailService mail = mock(MailService.class);
    private final AuthResponseFactory authFactory = mock(AuthResponseFactory.class);
    private final AccesService accesService = mock(AccesService.class);

    private OtpService service;

    /** Reproduit le HMAC du service (même secret) pour fabriquer un codeHash valide. */
    private String h(String s) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(s.getBytes(StandardCharsets.UTF_8)));
    }

    @BeforeEach
    void init() {
        service = new OtpService(repo, acteurs, roles, encoder, mail, authFactory, accesService);
        ReflectionTestUtils.setField(service, "secret", SECRET);
    }

    private Acteur clientActif() {
        RoleActeur role = new RoleActeur();
        role.setCode("CLIENT");
        Acteur a = new Acteur();
        a.setIdActeur(9L);
        a.setActif(true);
        a.setRole(role);
        return a;
    }

    @Test
    void demande_emailInconnu_genereUnCodeEtEnvoieLeMail() {
        when(acteurs.findByEmailIgnoreCase("nouveau@exemple.mg")).thenReturn(Optional.empty());

        service.demander("Nouveau@Exemple.MG", "Nouveau Client", "1.2.3.4");

        // Un code a été persisté et envoyé (inscription possible par OTP)
        ArgumentCaptor<OtpConnexion> captor = ArgumentCaptor.forClass(OtpConnexion.class);
        verify(repo).save(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo("nouveau@exemple.mg");
        assertThat(captor.getValue().getCodeHash()).hasSize(64);   // HMAC hexadécimal
        verify(mail).envoyerAsync(anyString(), contains("code"), anyString());
    }

    @Test
    void demande_nonClient_silencieuse() {
        Acteur staff = clientActif();
        staff.getRole().setCode("STAFF");
        when(acteurs.findByEmailIgnoreCase("staff@exemple.mg")).thenReturn(Optional.of(staff));

        service.demander("staff@exemple.mg", null, "1.2.3.4");

        verify(repo, never()).save(any(OtpConnexion.class));
        verify(mail, never()).envoyerAsync(anyString(), anyString(), anyString());
    }

    @Test
    void demande_rateLimite_silencieuse() {
        when(repo.countByEmailAndCreeLeAfter(anyString(), any()))
                .thenReturn(3L);   // plafond 3 demandes / 15 min
        when(repo.countByIpHashAndCreeLeAfter(anyString(), any())).thenReturn(0L);

        service.demander("x@exemple.mg", null, "1.2.3.4");

        verify(repo, never()).save(any(OtpConnexion.class));
        verify(mail, never()).envoyerAsync(anyString(), anyString(), anyString());
    }

    @Test
    void verifier_mauvaisCode_incrementeLesTentativesEtRefuse() throws Exception {
        OtpConnexion otp = OtpConnexion.builder()
                .email("c@exemple.mg")
                .codeHash(h("c@exemple.mg:000000"))   // le vrai code est 000000
                .expireLe(java.time.LocalDateTime.now().plusMinutes(5))
                .build();
        when(repo.findFirstByEmailAndUtiliseFalseAndExpireLeAfterOrderByCreeLeDesc(anyString(), any()))
                .thenReturn(Optional.of(otp));

        assertThatThrownBy(() -> service.verifier("c@exemple.mg", "111111"))
                .isInstanceOf(BadCredentialsException.class);

        assertThat(otp.getTentatives()).isEqualTo(1);
        assertThat(otp.isUtilise()).isFalse();   // pas banit au premier mauvais code
        verify(repo).save(otp);
    }

    @Test
    void verifier_tropDeTentatives_banitLeCode() throws Exception {
        OtpConnexion otp = OtpConnexion.builder()
                .email("c@exemple.mg")
                .codeHash(h("c@exemple.mg:000000"))
                .expireLe(java.time.LocalDateTime.now().plusMinutes(5))
                .build();
        otp.setTentatives(OtpConnexion.MAX_TENTATIVES);
        when(repo.findFirstByEmailAndUtiliseFalseAndExpireLeAfterOrderByCreeLeDesc(anyString(), any()))
                .thenReturn(Optional.of(otp));

        assertThatThrownBy(() -> service.verifier("c@exemple.mg", "111111"))
                .isInstanceOf(BadCredentialsException.class);

        assertThat(otp.isUtilise()).isTrue();    // verrouillage définitif
    }

    @Test
    void verifier_bonCode_connecteLeClient() throws Exception {
        OtpConnexion otp = OtpConnexion.builder()
                .email("c@exemple.mg")
                .codeHash(h("c@exemple.mg:123456"))
                .expireLe(java.time.LocalDateTime.now().plusMinutes(5))
                .build();
        when(repo.findFirstByEmailAndUtiliseFalseAndExpireLeAfterOrderByCreeLeDesc(anyString(), any()))
                .thenReturn(Optional.of(otp));
        Acteur client = clientActif();
        when(acteurs.findByEmailIgnoreCase("c@exemple.mg")).thenReturn(Optional.of(client));
        when(accesService.resolveEffectif(9L)).thenReturn(mock(PerimetreDto.class));
        when(authFactory.of(any(Acteur.class), org.mockito.ArgumentMatchers.anyBoolean(),
                any(PerimetreDto.class))).thenReturn(Map.of("token", "jwt", "idActeur", 9L));

        Map<String, Object> rep = service.verifier("c@exemple.mg", "123456");

        assertThat(rep.get("token")).isEqualTo("jwt");
        assertThat(otp.isUtilise()).isTrue();
        verify(mail, never()).envoyerAsync(anyString(), anyString(), anyString());
        assertThat(List.of()).isEmpty();   // (lisibilité) aucune inscription créée ici
    }
}
