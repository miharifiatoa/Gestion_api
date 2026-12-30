package org.solohotseApi.dto;

import org.junit.jupiter.api.Test;
import org.solohotseApi.dto.media.MediaDto;
import org.solohotseApi.entity.Media;
import org.solohotseApi.entity.MediaFichier;
import org.solohotseApi.entity.MediaMetadonnees;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Vérifie que le mapper « vue publique » stripe les données sensibles
 * (GPS, OCR, clés de stockage, indicateurs mineur / consentement)
 * tandis que la vue staff les conserve.
 */
class MediaDtoStripTest {

    private Media mediaSensible() {
        Media m = new Media();
        m.setIdMedia(1L);
        m.setTitre("Photo");
        m.setTypeMedia(Media.MediaType.PHOTO);
        m.setStatut(Media.MediaStatut.PRET);
        m.setContientMineur(true);
        m.setConsentement(true);
        m.setTexteExtrait("texte OCR sensible");

        MediaMetadonnees md = new MediaMetadonnees();
        md.setGpsLatitude(-18.88);
        md.setGpsLongitude(47.51);
        m.setMetadonnees(md);

        MediaFichier f = new MediaFichier();
        f.setIdFichier(10L);
        f.setVariante(MediaFichier.Variante.ORIGINAL.name());
        f.setCleObjet("media/secret-cle-objet.jpg");
        m.setFichiers(List.of(f));

        return m;
    }

    @Test
    void vuePubliceStripeLesDonneesSensibles() {
        MediaDto dto = MediaDto.from(mediaSensible(), true);

        assertThat(dto.getGpsLatitude()).isNull();
        assertThat(dto.getGpsLongitude()).isNull();
        assertThat(dto.getTexteExtrait()).isNull();
        assertThat(dto.getContientMineur()).isNull();
        assertThat(dto.getConsentement()).isNull();
        assertThat(dto.getFichiers()).hasSize(1);
        assertThat(dto.getFichiers().get(0).getCleObjet()).isNull();
        // les données non sensibles restent présentes
        assertThat(dto.getIdMedia()).isEqualTo(1L);
        assertThat(dto.getTitre()).isEqualTo("Photo");
    }

    @Test
    void vueStaffConserveTout() {
        MediaDto dto = MediaDto.from(mediaSensible(), false);

        assertThat(dto.getGpsLatitude()).isEqualTo(-18.88);
        assertThat(dto.getGpsLongitude()).isEqualTo(47.51);
        assertThat(dto.getTexteExtrait()).isEqualTo("texte OCR sensible");
        assertThat(dto.getContientMineur()).isTrue();
        assertThat(dto.getConsentement()).isTrue();
        assertThat(dto.getFichiers().get(0).getCleObjet()).isEqualTo("media/secret-cle-objet.jpg");
    }

    @Test
    void vueParDefautEstStaff() {
        // from(m) sans flag = vue interne complète
        MediaDto dto = MediaDto.from(mediaSensible());
        assertThat(dto.getGpsLatitude()).isEqualTo(-18.88);
        assertThat(dto.getFichiers().get(0).getCleObjet()).isEqualTo("media/secret-cle-objet.jpg");
    }
}
