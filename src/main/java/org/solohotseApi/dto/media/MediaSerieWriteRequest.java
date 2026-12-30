package org.solohotseApi.dto.media;

import jakarta.validation.constraints.*;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MediaSerieWriteRequest {
    @NotBlank @Size(max = 200)
    private String titre;

    private String description;

    @DecimalMin("-90") @DecimalMax("90")
    private Double latitude;

    @DecimalMin("-180") @DecimalMax("180")
    private Double longitude;

    @Min(1) @Max(10000)
    private Integer rayonM;

    @Min(0) @Max(360)
    private Integer azimutDeg;

    private Long idLocalisation;
    private Long idProgramme;
    private Boolean autoRattachement;
    private Long idMediaReference;
}