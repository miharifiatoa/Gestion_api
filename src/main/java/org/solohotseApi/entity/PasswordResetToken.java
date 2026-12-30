package org.solohotseApi.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name = "password_reset_token")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PasswordResetToken {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private String token;
    @OneToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_acteur", nullable = false)
    private Acteur acteur;
    @Column(nullable = false)
    private LocalDateTime expiryDate;
    @Builder.Default
    private Boolean used = false;
}