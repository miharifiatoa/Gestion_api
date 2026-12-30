package org.solohotseApi.specification;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;
import org.solohotseApi.entity.Media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * La recherche publique doit être limitée aux médias PRET et non supprimés :
 * {@code SearchSpecs.pretOnly()} est la spec combinée par SearchController
 * pour tout visiteur non staff (anonyme / client).
 */
class SearchSpecsPretOnlyTest {

    @Test
    void pretOnly_imposeStatutPretEtNonSupprime() {
        @SuppressWarnings("unchecked")
        Root<Media> root = mock(Root.class);
        @SuppressWarnings("unchecked")
        CriteriaQuery<Object> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        @SuppressWarnings("unchecked")
        Path<Object> pStatut = mock(Path.class);
        @SuppressWarnings("unchecked")
        Path<Object> pSupprime = mock(Path.class);
        Predicate statutPret = mock(Predicate.class);
        Predicate nonSupprime = mock(Predicate.class);
        Predicate combine = mock(Predicate.class);

        when(root.get("statut")).thenReturn(pStatut);
        when(root.get("supprimeLe")).thenReturn(pSupprime);
        when(cb.equal(pStatut, Media.MediaStatut.PRET)).thenReturn(statutPret);
        when(cb.isNull(pSupprime)).thenReturn(nonSupprime);
        when(cb.and(statutPret, nonSupprime)).thenReturn(combine);

        Predicate resultat = SearchSpecs.pretOnly().toPredicate(root, query, cb);

        assertThat(resultat).isSameAs(combine);
        verify(cb).equal(pStatut, eq(Media.MediaStatut.PRET));
        verify(cb).isNull(pSupprime);
    }

    @Test
    void pretOnly_neCiblePasLesAutresStatuts() {
        @SuppressWarnings("unchecked")
        Root<Media> root = mock(Root.class);
        @SuppressWarnings("unchecked")
        CriteriaQuery<Object> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        @SuppressWarnings("unchecked")
        Path<Object> pStatut = mock(Path.class);
        @SuppressWarnings("unchecked")
        Path<Object> pSupprime = mock(Path.class);
        when(root.get("statut")).thenReturn(pStatut);
        when(root.get("supprimeLe")).thenReturn(pSupprime);
        when(cb.equal(pStatut, Media.MediaStatut.PRET)).thenReturn(mock(Predicate.class));
        when(cb.isNull(pSupprime)).thenReturn(mock(Predicate.class));
        when(cb.and(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(mock(Predicate.class));

        SearchSpecs.pretOnly().toPredicate(root, query, cb);

        // Aucun autre statut (EN_ATTENTE, REJETE…) ne doit être comparé
        verify(cb, org.mockito.Mockito.never()).equal(pStatut, Media.MediaStatut.EN_ATTENTE);
        verify(cb, org.mockito.Mockito.never()).equal(pStatut, Media.MediaStatut.REJETE);
        verify(cb, org.mockito.Mockito.never()).equal(pStatut, Media.MediaStatut.EN_TRAITEMENT);
    }
}
