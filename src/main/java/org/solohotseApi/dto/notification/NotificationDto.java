package org.solohotseApi.dto.notification;

import lombok.*;
import org.solohotseApi.entity.Notification;

import java.time.LocalDateTime;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class NotificationDto {
    private Long idNotification;
    private String type;
    private String categorie;
    private String priorite;
    private Long idDestinataire;
    private String audience;
    private String titre;
    private String message;
    private String apercu;
    private String ressourceType;
    private Long ressourceId;
    private Long idActeurSource;
    private String lien;
    private Boolean lue;
    private LocalDateTime lueLe;
    private LocalDateTime creeLe;

    public static NotificationDto from(Notification n) {
        return NotificationDto.builder()
                .idNotification(n.getIdNotification())
                .type(n.getType().name())
                .idDestinataire(n.getIdDestinataire())
                .audience(n.getAudience() != null ? n.getAudience().name() : null)
                .titre(n.getTitre())
                .message(n.getMessage())
                .ressourceType(n.getRessourceType())
                .ressourceId(n.getRessourceId())
                .idActeurSource(n.getIdActeurSource())
                .lien(n.getLien())
                .lue(n.getLue())
                .lueLe(n.getLueLe())
                .creeLe(n.getCreeLe())
                .build();
    }
}