package org.solohotseApi.dto.media;

import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MediaSerieItemWriteRequest {
    @NotNull
    private Long idMedia;

    /** Optionnel : si absent, la date EXIF du média est utilisée. */
    private LocalDateTime datePrise;

    private String commentaire;
    private Boolean estReference;
}