package org.solohotseApi.dto;

import java.math.BigDecimal;
import java.util.List;

public record PanierDto(
        Long idPanier,
        Long idActeur,
        String nomActeur,                               // ← jointure à la lecture
        List<PanierLigneDto> lignes,
        BigDecimal total,
        String devise) {

    public record PanierLigneDto(
            Long idLigne, Long idMedia, String titreMedia,
            Integer quantite, BigDecimal prixUnitaire, String devise) {}
}
