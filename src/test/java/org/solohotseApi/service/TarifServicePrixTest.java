package org.solohotseApi.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.solohotseApi.entity.Media;
import org.solohotseApi.entity.MediaTarif;
import org.solohotseApi.entity.Licence;
import org.solohotseApi.entity.TarifBase;
import org.solohotseApi.repository.LicenceRepository;
import org.solohotseApi.repository.MediaRepository;
import org.solohotseApi.repository.MediaTarifHistoriqueRepository;
import org.solohotseApi.repository.MediaTarifRepository;
import org.solohotseApi.repository.TarifBaseRepository;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@code TarifService.calculer} est LA source de vérité du prix à la commande :
 * vente (PRET, non supprimé, en vente), consentement (personne / mineur),
 * licence (connue, active, coefficient valide), et prix = base × coefficient.
 */
class TarifServicePrixTest {

    private final MediaRepository mediaRepo = mock(MediaRepository.class);
    private final MediaTarifRepository mediaTarifRepo = mock(MediaTarifRepository.class);
    private final MediaTarifHistoriqueRepository histoRepo = mock(MediaTarifHistoriqueRepository.class);
    private final TarifBaseRepository tarifBaseRepo = mock(TarifBaseRepository.class);
    private final LicenceRepository licenceRepo = mock(LicenceRepository.class);
    private final MediaPriceResolver priceResolver = mock(MediaPriceResolver.class);
    private final org.solohotseApi.audit.AuditTrailService audit = mock(org.solohotseApi.audit.AuditTrailService.class);

    private final TarifService service = new TarifService(
            mediaRepo, mediaTarifRepo, histoRepo, tarifBaseRepo, licenceRepo, audit, priceResolver);

    @BeforeEach
    void mediaVendable() {
        Media m = new Media();
        m.setIdMedia(1L);
        m.setTypeMedia(Media.MediaType.PHOTO);
        m.setStatut(Media.MediaStatut.PRET);
        m.setContientPersonne(false);
        m.setContientMineur(false);
        m.setConsentement(false);
        when(mediaRepo.findById(1L)).thenReturn(Optional.of(m));

        Licence web = Licence.builder()
                .code("WEB").libelle("Web").coefficient(new BigDecimal("2.00")).actif(true)
                .build();
        when(licenceRepo.findById("WEB")).thenReturn(Optional.of(web));
        when(mediaTarifRepo.findByIdMedia(1L)).thenReturn(Optional.empty());
    }

    private TarifBase tarifBasePhoto() {
        return TarifBase.builder()
                .typeMedia("PHOTO").prix(new BigDecimal("5.00")).devise("EUR")
                .build();
    }

    @Test
    void calculer_auTarifDuType_prixBaseFoisCoefficient() {
        when(tarifBaseRepo.findById("PHOTO")).thenReturn(Optional.of(tarifBasePhoto()));

        TarifService.Prix px = service.calculer(1L, "WEB");

        assertThat(px.montant()).isEqualByComparingTo("10.00");
        assertThat(px.devise()).isEqualTo("EUR");
        assertThat(px.licence()).isEqualTo("WEB");
    }

    @Test
    void calculer_avecSurchargeMedia_prioritaire() {
        when(mediaTarifRepo.findByIdMedia(1L)).thenReturn(Optional.of(MediaTarif.builder()
                .idMedia(1L).prixBase(new BigDecimal("10.00")).devise("EUR").enVente(true)
                .build()));

        TarifService.Prix px = service.calculer(1L, "WEB");

        assertThat(px.montant()).isEqualByComparingTo("20.00");
        assertThat(px.devise()).isEqualTo("EUR");
    }

    @Test
    void calculer_consentementManquant_refuse() {
        Media m = mediaRepo.findById(1L).orElseThrow();
        m.setContientPersonne(true);
        m.setConsentement(false);

        assertThatThrownBy(() -> service.calculer(1L, "WEB"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Consentement");
    }

    @Test
    void calculer_consentementMineurManquant_refuse() {
        Media m = mediaRepo.findById(1L).orElseThrow();
        m.setContientMineur(true);
        m.setConsentement(false);

        assertThatThrownBy(() -> service.calculer(1L, "WEB"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Consentement");
    }

    @Test
    void calculer_mediaNonPret_refuse() {
        mediaRepo.findById(1L).orElseThrow().setStatut(Media.MediaStatut.EN_ATTENTE_VALIDATION);

        assertThatThrownBy(() -> service.calculer(1L, "WEB"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("non disponible");
    }

    @Test
    void calculer_mediaSupprime_refuse() {
        mediaRepo.findById(1L).orElseThrow()
                .setSupprimeLe(java.time.LocalDateTime.now());

        assertThatThrownBy(() -> service.calculer(1L, "WEB"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void calculer_licenceInactive_refuse() {
        when(tarifBaseRepo.findById("PHOTO")).thenReturn(Optional.of(tarifBasePhoto()));
        when(licenceRepo.findById("WEB")).thenReturn(Optional.of(
                Licence.builder().code("WEB").coefficient(new BigDecimal("2.00")).actif(false).build()));

        assertThatThrownBy(() -> service.calculer(1L, "WEB"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Licence");
    }

    @Test
    void calculer_licenceInconnue_refuse() {
        when(licenceRepo.findById("INEXISTANTE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.calculer(1L, "INEXISTANTE"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Licence");
    }

    @Test
    void calculer_mediaRetireDeLaVente_refuse() {
        when(mediaTarifRepo.findByIdMedia(1L)).thenReturn(Optional.of(MediaTarif.builder()
                .idMedia(1L).prixBase(new BigDecimal("10.00")).devise("EUR").enVente(false)
                .build()));

        assertThatThrownBy(() -> service.calculer(1L, "WEB"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("retiré de la vente");
    }

    @Test
    void calculer_coefficientInvalide_refuse() {
        when(tarifBaseRepo.findById("PHOTO")).thenReturn(Optional.of(tarifBasePhoto()));
        when(licenceRepo.findById("WEB")).thenReturn(Optional.of(
                Licence.builder().code("WEB").coefficient(BigDecimal.ZERO).actif(true).build()));

        assertThatThrownBy(() -> service.calculer(1L, "WEB"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Coefficient");
    }
}
