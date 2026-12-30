package org.solohotseApi.repository;

import org.solohotseApi.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /** Notifications non lues pour une audience donnée (ex. ADMIN). */
    @Query("""
        SELECT n FROM Notification n
        WHERE n.audience = :audience AND n.lue = false
        ORDER BY n.creeLe DESC
    """)
    List<Notification> nonLuesParAudience(@Param("audience") Notification.Audience audience);

    /** Compte simple par destinataire. */
    long countByIdDestinataireAndLueFalse(Long idDestinataire);

    /**
     * Boîte de réception : destinataire direct, audience TOUS, et audience ADMIN
     * uniquement si {@code voirAdmin} (staff). Un client ne doit JAMAIS voir
     * les notifications d'audience ADMIN.
     */
    @Query("""
        SELECT n FROM Notification n
        WHERE (n.idDestinataire = :idActeur
               OR n.audience = org.solohotseApi.entity.Notification.Audience.TOUS
               OR (:voirAdmin = true AND n.audience = org.solohotseApi.entity.Notification.Audience.ADMIN))
        ORDER BY n.priorite DESC, n.creeLe DESC
    """)
    Page<Notification> inbox(@Param("idActeur") Long idActeur, @Param("voirAdmin") boolean voirAdmin, Pageable pageable);

    @Query("""
        SELECT COUNT(n) FROM Notification n
        WHERE (n.idDestinataire = :idActeur
               OR n.audience = org.solohotseApi.entity.Notification.Audience.TOUS
               OR (:voirAdmin = true AND n.audience = org.solohotseApi.entity.Notification.Audience.ADMIN))
          AND n.lue = false
    """)
    long countNonLues(@Param("idActeur") Long idActeur, @Param("voirAdmin") boolean voirAdmin);

    @Query("""
        SELECT COUNT(n) FROM Notification n
        WHERE n.type = :type AND n.lue = false
          AND (n.idDestinataire = :idActeur OR n.audience IN ('ADMIN','TOUS'))
    """)
    long countNonLuesParType(@Param("idActeur") Long idActeur, @Param("type") Notification.Type type);

    @Modifying
    @Query("DELETE FROM Notification n WHERE n.lue = true AND n.creeLe < :avant")
    int purgerLuesAvant(@Param("avant") LocalDateTime avant);
}