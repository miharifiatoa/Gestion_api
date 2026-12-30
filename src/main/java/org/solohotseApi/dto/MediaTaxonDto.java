package org.solohotseApi.dto.media;

import lombok.*;
import org.solohotseApi.entity.MediaTaxon;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MediaTaxonDto {
    private Long idTaxon;
    private String axe;            // CATEGORIE | NATURE
    private String code;
    private String libelle;
    private String description;
    private Long idParent;
    private Integer ordre;
    private Boolean actif;

    public static MediaTaxonDto from(MediaTaxon t) {
        return MediaTaxonDto.builder()
                .idTaxon(t.getIdTaxon())
                .axe(t.getAxe().name())
                .code(t.getCode())
                .libelle(t.getLibelle())
                .description(t.getDescription())
                .idParent(t.getIdParent())
                .ordre(t.getOrdre())
                .actif(t.getActif())
                .build();
    }
}