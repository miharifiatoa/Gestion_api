package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "media_traitement", indexes = {
        @Index(columnList = "statut, creeLe"),
        @Index(columnList = "idMedia, statut")   // finalizeIfDone : count par média
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MediaTraitement {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idTraitement;

    @Column(nullable = false)
    private Long idMedia;

    @Column(nullable = false, length = 30)
    private String etape; // VALIDATION, ANTIVIRUS, EXIF, VARIANTES, HASH, BLURHASH, COUVERTURE, TEXTE

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String statut = "PENDING"; // PENDING, RUNNING, DONE, FAILED

    @Column(columnDefinition = "TEXT")
    private String erreur;

    @Builder.Default
    private LocalDateTime creeLe = LocalDateTime.now();
    private LocalDateTime termineLe;

    /** Instant de réservation par un worker : permet de reprendre les RUNNING bloqués (crash). */
    private LocalDateTime demarreLe;
}