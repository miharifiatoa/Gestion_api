package org.solohotseApi.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "tarif_base")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TarifBase {
    @Id
    @Column(length = 20) private String typeMedia;
    @Column(nullable = false, precision = 12, scale = 2) private BigDecimal prix;
    @Column(nullable = false, length = 3) @Builder.Default private String devise = "EUR";
}