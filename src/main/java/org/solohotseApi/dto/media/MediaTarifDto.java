package org.solohotseApi.dto.media;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.solohotseApi.entity.MediaTarif;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * DTO représentant le tarif propre d'un média.
 * Renvoyé par GET /api/media/{id}/tarif
 * Mis à jour par PUT /api/media/{id}/tarif
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MediaTarifDto {

    private Long idTarif;
    private Long idMedia;
    private BigDecimal prixBase;
    private String devise;
    private Boolean enVente;
    private LocalDateTime creeLe;
    private LocalDateTime modifieLe;

    /**
     * Mapper depuis l'entité MediaTarif.
     *
     * ⚠️ Utilise t.getIdMedia() (colonne directe) et non t.getMedia().getIdMedia()
     *    pour éviter LazyInitializationException hors transaction.
     */
    public static MediaTarifDto from(MediaTarif t) {
        if (t == null) return null;
        return MediaTarifDto.builder()
                .idTarif(t.getIdTarif())
                .idMedia(t.getIdMedia())
                .prixBase(t.getPrixBase())
                .devise(t.getDevise())
                .enVente(t.getEnVente())
                .modifieLe(t.getModifieLe())
                .build();
    }
}