package org.solohotseApi.repository;

import org.solohotseApi.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface MediaRepository extends JpaRepository<Media, Long>, JpaSpecificationExecutor<Media> {
    Optional<Media> findByFichiers_CleObjet(String cleObjet);

    @Query("select m from Media m where m.statut = :statut and m.supprimeLe is null order by m.creeLe asc")
    List<Media> findByStatut(@Param("statut") Media.MediaStatut statut);

    /** F-20 : dépôts jamais confirmés au-delà de la fenêtre (purge planifiée). */
    List<Media> findByStatutAndCreeLeBefore(@Param("statut") Media.MediaStatut statut,
                                            @Param("limite") java.time.LocalDateTime limite);

    /**
     * Récupère tous les médias d'un type donné (PHOTO, VIDEO, etc.).
     * Utilisé par MediaPriceResolver.resolvePrixPourType() pour
     * recalculer les prix affichés après une modification de la grille.
     */
    List<Media> findByTypeMedia(Media.MediaType type);
    List<Media> findByStatutAndTypeMedia(Media.MediaStatut statut, Media.MediaType typeMedia);
}

