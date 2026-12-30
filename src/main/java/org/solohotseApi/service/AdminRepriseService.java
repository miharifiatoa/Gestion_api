package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.solohotseApi.entity.Media;
import org.solohotseApi.entity.MediaFichier;
import org.solohotseApi.entity.MediaTraitement;
import org.solohotseApi.repository.MediaFichierRepository;
import org.solohotseApi.repository.MediaRepository;
import org.solohotseApi.repository.MediaTraitementRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Tâche d'administration : crée l'étape APERCU pour les photos PRET qui n'en ont pas.
 * À lancer manuellement (ou via un endpoint admin) pour rattraper les médias existants.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminRepriseService {

    private final MediaRepository mediaRepo;
    private final MediaFichierRepository fichierRepo;
    private final MediaTraitementRepository traitementRepo;

    @Transactional
    public int enqueueApercuPourPhotosSansApercu() {
        List<Media> photos = mediaRepo.findByStatutAndTypeMedia(
                Media.MediaStatut.PRET, Media.MediaType.PHOTO);

        int enqueued = 0;
        for (Media m : photos) {
            boolean hasApercu = fichierRepo
                    .findByMedia_IdMediaAndVariante(m.getIdMedia(), "APERCU")
                    .isPresent();
            if (hasApercu) continue;

            boolean alreadyQueued = traitementRepo
                    .countByIdMediaAndStatutIn(m.getIdMedia(), List.of("PENDING", "RUNNING")) > 0;
            if (alreadyQueued) continue;

            traitementRepo.save(MediaTraitement.builder()
                    .idMedia(m.getIdMedia())
                    .etape("APERCU")
                    .build());

            // Remettre en traitement pour que le worker traite l'APERCU
            m.setStatut(Media.MediaStatut.EN_TRAITEMENT);
            m.setModifieLe(LocalDateTime.now());
            mediaRepo.save(m);

            enqueued++;
        }

        log.info("Reprise APERCU : {} photo(s) enfilée(s)", enqueued);
        return enqueued;
    }
}