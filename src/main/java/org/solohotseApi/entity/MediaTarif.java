package org.solohotseApi.entity;


import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "media_tarif")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MediaTarif {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long idTarif;
    @Column(nullable = false, unique = true) private Long idMedia;
    @Column(nullable = false, precision = 12, scale = 2) private BigDecimal prixBase;
    @Column(nullable = false, length = 3) @Builder.Default private String devise = "EUR";
    @Column(nullable = false) @Builder.Default private Boolean enVente = true;
    @Column(length = 100) private String fixePar;
    private LocalDateTime modifieLe;
}