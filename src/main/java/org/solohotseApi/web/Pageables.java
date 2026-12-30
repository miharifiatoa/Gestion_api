package org.solohotseApi.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/**
 * Bornage des pages reçues du client : un {@code ?size=100000} ne doit pas
 * pouvoir charger des dizaines de milliers de lignes (mémoire + temps de
 * réponse). Les contrôleurs applicatifs fixent leur propre plafond.
 */
public final class Pageables {

    private Pageables() {}

    /**
     * Renvoie une page équivalente avec taille plafonnée et numéro non négatif.
     * Le tri d'origine est conservé.
     */
    public static Pageable borne(Pageable p, int tailleMax) {
        if (p == null) return PageRequest.of(0, tailleMax);
        int taille = Math.min(Math.max(1, p.getPageSize()), tailleMax);
        int page = Math.max(0, p.getPageNumber());
        return PageRequest.of(page, taille, p.getSort());
    }
}
