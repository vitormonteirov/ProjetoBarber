package dev.vitor.barbearia.ProjetoBarber.cliente;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "cliente")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClienteModel {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String nome;
    private String telefone;

    @Column(unique = true)
    private String email;

    @Builder.Default
    @Column(nullable = false)
    private Boolean ativo = true;

    @PrePersist
    @PreUpdate
    void normalizarEmail() {
        this.email = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(this.email);
        if (this.ativo == null) {
            this.ativo = true;
        }
    }
}
