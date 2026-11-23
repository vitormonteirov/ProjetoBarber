package dev.vitor.barbearia.ProjetoBarber.usuario;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

@Entity
@Table(name = "usuario")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UsuarioModel implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String senha;

    @Column(nullable = false)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Builder.Default
    @Column(nullable = false)
    private Boolean ativo = true;

    @Builder.Default
    @Column(name = "token_version", nullable = false)
    private Integer tokenVersion = 0;

    @PrePersist
    @PreUpdate
    void normalizarCampos() {
        if (this.email != null) {
            this.email = SecurityUtils.normalizeEmail(this.email);
        }
        if (this.ativo == null) {
            this.ativo = true;
        }
        if (this.tokenVersion == null) {
            this.tokenVersion = 0;
        }
    }

    public int getTokenVersionSeguro() {
        return this.tokenVersion != null ? this.tokenVersion : 0;
    }

    public void incrementarTokenVersion() {
        this.tokenVersion = getTokenVersionSeguro() + 1;
    }

    public boolean isGestor() {
        return this.role == Role.ROLE_GESTOR;
    }

    public boolean isBarbeiro() {
        return this.role == Role.ROLE_BARBEIRO;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(role.name()));
    }

    @Override
    public String getPassword() {
        return this.senha;
    }

    @Override
    public String getUsername() {
        return this.email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return Boolean.TRUE.equals(this.ativo);
    }
}
