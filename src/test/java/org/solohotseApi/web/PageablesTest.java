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
        // Spring MVC refuse déjà les params négatifs avant le contrôleur ;
        // Pageables reste défensif (Pageable mocké : PageRequest.of validerait).
        Pageable p = org.mockito.Mockito.mock(Pageable.class);
        org.mockito.Mockito.when(p.getPageNumber()).thenReturn(-2);
        org.mockito.Mockito.when(p.getPageSize()).thenReturn(20);
        org.mockito.Mockito.when(p.getSort()).thenReturn(Sort.unsorted());

        Pageable b = Pageables.borne(p, 50);
        assertThat(b.getPageNumber()).isZero();
        assertThat(b.getPageSize()).isEqualTo(20);
    }

    @Test
    void tailleNulleOuNegative_estRameneeAUn() {
        Pageable p = org.mockito.Mockito.mock(Pageable.class);
        org.mockito.Mockito.when(p.getPageNumber()).thenReturn(0);
        org.mockito.Mockito.when(p.getPageSize()).thenReturn(0);
        org.mockito.Mockito.when(p.getSort()).thenReturn(Sort.unsorted());

        assertThat(Pageables.borne(p, 50).getPageSize()).isEqualTo(1);
    }

    @Test
    void pageableAbsent_donneUnePageParDefautPlafonnee() {
        Pageable b = Pageables.borne(null, 50);
        assertThat(b.getPageNumber()).isZero();
        assertThat(b.getPageSize()).isEqualTo(50);
    }
}
