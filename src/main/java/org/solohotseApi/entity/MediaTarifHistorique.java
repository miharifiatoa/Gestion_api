package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "media_tarif_historique", indexes = @Index(columnList = "idMedia"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MediaTarifHistorique {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long idHisto;
    @Column(nullable = false) private Long idMedia;
    @Column(precision = 12, scale = 2) private BigDecimal ancienPrix;
    @Column(nullable = false, precision = 12, scale = 2) private BigDecimal nouveauPrix;
    @Column(nullable = false, length = 3) private String devise;
    @Column(nullable = false, length = 100) private String modifiePar;
    @Builder.Default private LocalDateTime modifieLe = LocalDateTime.now();
}