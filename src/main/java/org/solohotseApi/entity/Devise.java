package org.solohotseApi.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "devise")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Devise {
    @Id
    @Column(length = 3)
    private String code;              // EUR, USD, MGA

    @Column(nullable = false, length = 100)
    private String libelle;

    @Column(nullable = false, length = 10)
    private String symbole;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal plafond;

    @Column(nullable = false)
    @Builder.Default
    private Boolean actif = true;

    @Builder.Default
    private Integer ordre = 0;

    /** 1 devise = X USD (base commune). */
    @Column(name = "taux_vers_usd", precision = 12, scale = 6)
    @Builder.Default
    private BigDecimal tauxVersUsd = BigDecimal.ONE;

    /** Date de dernière mise à jour du taux. */
    @Column(name = "taux_mis_a_jour_le")
    private LocalDateTime tauxMisAJourLe;
}