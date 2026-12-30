package org.solohotseApi.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "licence")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Licence {
    @Id
    @Column(length = 20) private String code;
    @Column(nullable = false, length = 100) private String libelle;
    @Column(columnDefinition = "TEXT") private String description;
    @Column(nullable = false, precision = 5, scale = 2) private BigDecimal coefficient;
    @Column(nullable = false, length = 20) @Builder.Default private String variante = "ORIGINAL";
    @Column(name = "est_exclusive", nullable = false) @Builder.Default private Boolean exclusive = false;
    @Column(nullable = false) @Builder.Default private Boolean actif = true;
}