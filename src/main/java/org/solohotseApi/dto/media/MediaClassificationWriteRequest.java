package org.solohotseApi.dto.media;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MediaClassificationWriteRequest {

    private Long idCategorie;
    private Long idNature;

    @Size(max = 10)
    private String langue;

    private List<String> motsCles;

    /**
     * Convertit ce WriteRequest en DTO complet (pour le service).
     * ⚠️ Le type de retour doit être MediaClassificationDto, PAS MediaClassificationWriteRequest.
     */
    public MediaClassificationDto toDto() {
        return MediaClassificationDto.builder()
                .idCategorie(idCategorie)
                .idNature(idNature)
                .langue(langue)
                .motsCles(motsCles)
                .build();
    }
}