package org.solohotseApi.dto.media;

import lombok.*;
import java.time.LocalDateTime;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MediaSerieItemDto {
    private Long idItem;
    private Long idSerie;
    private Long idMedia;
    private String mediaTitre;       // enrichi
    private String mediaCleObjet;    // enrichi (pour miniature)
    private LocalDateTime datePrise;
    private Integer annee;
    private String saison;           // PLUIES | SECHE
    private String saisonLibelle;
    private String commentaire;
    private Boolean estReference;
    private String origine;
    private LocalDateTime creeLe;
}