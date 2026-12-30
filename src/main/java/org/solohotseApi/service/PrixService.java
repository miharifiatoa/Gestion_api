package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.Media;
import org.solohotseApi.entity.MediaTarif;
import org.solohotseApi.repository.MediaTarifRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class PrixService {

    private final MediaTarifRepository mediaTarifRepo;

    public record Prix(BigDecimal montant, String devise) {}

    /** Prix effectif d'un média : MediaTarif si présent et en vente, sinon refus. */
    public Prix prixEffectif(Media media) {
        if (media.getStatut() != Media.MediaStatut.PRET) {
            throw new IllegalStateException("Média non vendable (statut " + media.getStatut() + ")");
        }
        MediaTarif t = mediaTarifRepo.findByIdMedia(media.getIdMedia())
                .orElseThrow(() -> new IllegalStateException(
                        "Aucun prix défini pour le média " + media.getIdMedia()));
        if (!Boolean.TRUE.equals(t.getEnVente())) {
            throw new IllegalStateException("Média retiré de la vente : " + media.getIdMedia());
        }
        return new Prix(t.getPrixBase(), t.getDevise());
    }
}
