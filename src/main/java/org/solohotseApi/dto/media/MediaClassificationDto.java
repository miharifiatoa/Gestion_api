package org.solohotseApi.dto.media;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.solohotseApi.entity.MediaClassification;

import java.util.Collections;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MediaClassificationDto {

    private Long idMedia;
    private Long idCategorie;
    private String categorieLibelle;   // enrichi (via jointure)
    private Long idNature;
    private String natureLibelle;      // enrichi (via jointure)
    private String langue;
    private List<String> motsCles;

    /**
     * Mapper depuis l'entité MediaClassification (sans enrichissement).
     * Utilise getIdMedia() (colonne directe) pour éviter LazyInitializationException.
     *
     * ⚠️ categorieLibelle et natureLibelle resteront null avec ce mapper.
     *    Pour les enrichir, utilisez la version surchargée from(entity, categorieLibelle, natureLibelle)
     *    ou enrichissez côté service après coup.
     */
    public static MediaClassificationDto from(MediaClassification c) {
        if (c == null) return null;
        return MediaClassificationDto.builder()
                .idMedia(c.getIdMedia())
                .idCategorie(c.getIdCategorie())
                .idNature(c.getIdNature())
                .langue(c.getLangue())
                .motsCles(c.getMotsCles() != null ? Collections.singletonList(c.getMotsCles()) : Collections.emptyList())
                .build();
    }

    /**
     * Mapper enrichi avec les libellés (catégorie / nature).
     * Utilisé quand le service a déjà résolu les taxons pour éviter le N+1.
     */
    public static MediaClassificationDto from(
            MediaClassification c,
            String categorieLibelle,
            String natureLibelle
    ) {
        if (c == null) return null;
        return MediaClassificationDto.builder()
                .idMedia(c.getIdMedia())
                .idCategorie(c.getIdCategorie())
                .categorieLibelle(categorieLibelle)
                .idNature(c.getIdNature())
                .natureLibelle(natureLibelle)
                .langue(c.getLangue())
                .motsCles(c.getMotsCles() != null ? Collections.singletonList(c.getMotsCles()) : Collections.emptyList())
                .build();
    }
}