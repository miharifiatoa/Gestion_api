package org.solohotseApi.dto.media;

import lombok.*;
import java.time.LocalDateTime;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MediaSerieDto {
    private Long idSerie;
    private String titre;
    private String description;
    private Double latitude;
    private Double longitude;
    private Integer rayonM;
    private Integer azimutDeg;
    private Long idLocalisation;
    private Long idProgramme;
    private Boolean autoRattachement;
    private Long idMediaReference;
    private String creePar;
    private LocalDateTime creeLe;

    // stats
    private Long nbItems;
    private LocalDateTime debut;
    private LocalDateTime fin;
}