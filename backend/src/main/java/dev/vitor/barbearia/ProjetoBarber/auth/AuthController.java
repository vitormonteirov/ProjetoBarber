package dev.vitor.barbearia.ProjetoBarber.auth;

import dev.vitor.barbearia.ProjetoBarber.cliente.ExclusaoContaService;
import dev.vitor.barbearia.ProjetoBarber.security.TokenService;
import org.springframework.web.bind.annotation.RequestAttribute;

import java.time.Instant;
import org.springframework.security.access.prepost.PreAuthorize;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final ExclusaoContaService exclusaoContaService;

    @PostMapping("/registrar")
    public ResponseEntity<LoginResponseDTO> registrar(@RequestBody @Valid RegistroDTO dto) {
        LoginResponseDTO response = authService.registrar(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponseDTO> login(@RequestBody @Valid LoginDTO dto) {
        LoginResponseDTO response = authService.login(dto);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponseDTO> refresh(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestAttribute(name = TokenService.REQUEST_ATTR_AUTH_TIME, required = false) Instant authTime) {
        if (userDetails == null || authTime == null) {
            throw new AccessDeniedException("Sessão inválida ou expirada.");
        }
        return ResponseEntity.ok(authService.renovarSessao(userDetails.getUsername(), authTime));
    }

    @PatchMapping("/alterar-senha")
    public ResponseEntity<Void> alterarSenha(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody @Valid AlterarSenhaDTO dto) {
        if (userDetails == null) {
            throw new AccessDeniedException("Usuário não autenticado.");
        }
        authService.alterarSenha(userDetails.getUsername(), dto);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new AccessDeniedException("Usuário não autenticado.");
        }
        authService.revogarSessoes(userDetails.getUsername());
        return ResponseEntity.noContent().build();
    }

    /**
     * Autoexclusão de conta do cliente (LGPD art. 18, VI). Anonimiza os dados pessoais, cancela
     * agendamentos futuros e revoga todas as sessões. Exige a senha atual. Sob /api/auth/**, herda o
     * rate limiting de autenticação contra força bruta da senha.
     */
    @PostMapping("/excluir-conta")
    @PreAuthorize("hasRole('CLIENTE')")
    public ResponseEntity<Void> excluirConta(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody @Valid ExcluirContaDTO dto) {
        if (userDetails == null) {
            throw new AccessDeniedException("Usuário não autenticado.");
        }
        exclusaoContaService.excluirPropriaConta(userDetails.getUsername(), dto.senha());
        return ResponseEntity.noContent().build();
    }
}
