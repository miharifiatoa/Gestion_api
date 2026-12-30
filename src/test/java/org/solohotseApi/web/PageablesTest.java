package org.solohotseApi.web;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

/** Bornage des pages client : {@code ?size=100000} est plafonné. */
class PageablesTest {

    @Test
    void tailleExcessive_estPlafonnee() {
        Pageable b = Pageables.borne(PageRequest.of(0, 100_000), 50);
        assertThat(b.getPageSize()).isEqualTo(50);
        assertThat(b.getPageNumber()).isZero();
    }

    @Test
    void tailleNormale_estConservee() {
        Pageable b = Pageables.borne(PageRequest.of(3, 20), 50);
        assertThat(b.getPageSize()).isEqualTo(20);
        assertThat(b.getPageNumber()).isEqualTo(3);
    }

    @Test
    void leTriEstConserve() {
        Pageable b = Pageables.borne(
                PageRequest.of(0, 500, Sort.by(Sort.Direction.DESC, "creeLe")), 50);
        assertThat(b.getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "creeLe"));
    }

    @Test
    void pageNegative_estRameneeAZero() {
        Pageable b = Pageables.borne(PageRequest.of(-2, 20), 50);
        assertThat(b.getPageNumber()).isZero();
    }

    @Test
    void tailleNulleOuNegative_estRameneeAUn() {
        assertThat(Pageables.borne(PageRequest.of(0, 0), 50).getPageSize()).isEqualTo(1);
        assertThat(Pageables.borne(PageRequest.of(0, -10), 50).getPageSize()).isEqualTo(1);
    }

    @Test
    void pageableAbsent_donneUnePageParDefautPlafonnee() {
        Pageable b = Pageables.borne(null, 50);
        assertThat(b.getPageNumber()).isZero();
        assertThat(b.getPageSize()).isEqualTo(50);
    }
}
