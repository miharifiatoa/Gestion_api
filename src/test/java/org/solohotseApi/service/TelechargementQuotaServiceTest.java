package org.solohotseApi.service;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Quota applicatif de téléchargements : fenêtre glissante d'une heure par
 * acteur, 429 au-delà du plafond, isolation par acteur.
 */
class TelechargementQuotaServiceTest {

    private TelechargementQuotaService service(int max) {
        TelechargementQuotaService s = new TelechargementQuotaService(max);
        return s;
    }

    @Test
    void sousLePlafond_lesReservationsPassent() {
        TelechargementQuotaService s = service(3);
        assertThatCode(() -> {
            s.verifierEtReserver(1L);
            s.verifierEtReserver(1L);
            s.verifierEtReserver(1L);
        }).doesNotThrowAnyException();
        assertThat(s.restants(1L)).isZero();
    }

    @Test
    void auDelaDuPlafond_renvoie429() {
        TelechargementQuotaService s = service(2);
        s.verifierEtReserver(1L);
        s.verifierEtReserver(1L);

        assertThatThrownBy(() -> s.verifierEtReserver(1L))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value())
                        .isEqualTo(429));
    }

    @Test
    void lesActeursSontIsolés() {
        TelechargementQuotaService s = service(1);
        s.verifierEtReserver(1L);

        // L'acteur 2 n'est pas affecté par le quota de l'acteur 1
        assertThatCode(() -> s.verifierEtReserver(2L)).doesNotThrowAnyException();
        assertThatThrownBy(() -> s.verifierEtReserver(1L))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void laFenetreGlissante_remetLeQuotaDisponible() {
        TelechargementQuotaService s = service(1);
        s.verifierEtReserver(1L);
        assertThatThrownBy(() -> s.verifierEtReserver(1L))
                .isInstanceOf(ResponseStatusException.class);

        // Simule un téléchargement vieux de 2 h : sorti de la fenêtre d'une heure
        @SuppressWarnings("unchecked")
        java.util.Map<Long, Deque<Instant>> hits =
                (java.util.Map<Long, Deque<Instant>>) ReflectionTestUtils.getField(s, "hits");
        Deque<Instant> file = hits.get(1L);
        file.clear();
        file.addLast(Instant.now().minus(java.time.Duration.ofHours(2)));

        assertThatCode(() -> s.verifierEtReserver(1L)).doesNotThrowAnyException();
    }

    @Test
    void plafondMinimal_auMoinsUn() {
        TelechargementQuotaService s = service(0);   // 0 ou négatif → 1
        assertThat(s.restants(9L)).isEqualTo(1);
    }

    @Test
    void acteurAbsent_rienNeSePasse() {
        TelechargementQuotaService s = service(1);
        assertThatCode(() -> s.verifierEtReserver(null)).doesNotThrowAnyException();
    }
}
