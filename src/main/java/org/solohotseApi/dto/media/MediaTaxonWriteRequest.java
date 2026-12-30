package org.solohotseApi.dto.media;

import jakarta.validation.constraints.*;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MediaTaxonWriteRequest {
    @NotBlank @Pattern(regexp = "CATEGORIE|NATURE", message = "axe invalide")
    private String axe;

    @NotBlank @Size(max = 60)
    private String code;

    @NotBlank @Size(max = 120)
    private String libelle;

    private String description;
    private Long idParent;
    private Integer ordre;
    private Boolean actif;
}