package dev.vitor.barbearia.ProjetoBarber.auth;

import dev.vitor.barbearia.ProjetoBarber.security.TokenService;
import dev.vitor.barbearia.ProjetoBarber.senha.EsqueciSenhaDTO;
import dev.vitor.barbearia.ProjetoBarber.senha.RedefinicaoSenhaService;
import dev.vitor.barbearia.ProjetoBarber.senha.RedefinirSenhaDTO;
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
    private final RedefinicaoSenhaService redefinicaoSenhaService;
    private final dev.vitor.barbearia.ProjetoBarber.security.RotacaoSessaoRegistry rotacaoSessaoRegistry;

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

    /**
     * Pede um link de redefinição de senha por e-mail. Responde sempre 202, exista ou não a conta
     * (não revela quais e-mails estão cadastrados). Sob /api/auth/**, herda o rate limiting de autenticação.
     */
    @PostMapping("/esqueci-senha")
    public ResponseEntity<Void> esqueciSenha(@RequestBody @Valid EsqueciSenhaDTO dto) {
        redefinicaoSenhaService.solicitarPorEmail(dto.email());
        return ResponseEntity.accepted().build();
    }

    /** Define a nova senha a partir do link recebido. Encerra todas as sessões abertas da conta. */
    @PostMapping("/redefinir-senha")
    public ResponseEntity<Void> redefinirSenha(@RequestBody @Valid RedefinirSenhaDTO dto) {
        redefinicaoSenhaService.redefinir(dto.token(), dto.novaSenha());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponseDTO> refresh(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestAttribute(name = TokenService.REQUEST_ATTR_AUTH_TIME, required = false) Instant authTime,
            @RequestAttribute(name = TokenService.REQUEST_ATTR_JTI, required = false) String jti,
            @RequestAttribute(name = TokenService.REQUEST_ATTR_EXPIRES_AT, required = false) Instant expiresAt,
            jakarta.servlet.http.HttpServletRequest request) {
        if (userDetails == null || authTime == null) {
            throw new AccessDeniedException("Sessão inválida ou expirada.");
        }
        // Rotação: cada token só pode ser renovado uma vez. Um segundo refresh com o mesmo token (fora
        // da janela de tolerância) indica token duplicado/vazado: revoga todas as sessões da conta.
        var uso = rotacaoSessaoRegistry.registrarUso(jti, expiresAt,
                dev.vitor.barbearia.ProjetoBarber.security.RotacaoSessaoRegistry.impressaoDispositivo(request));
        if (uso == dev.vitor.barbearia.ProjetoBarber.security.RotacaoSessaoRegistry.ResultadoUso.REUSO_DETECTADO) {
            authService.revogarSessoes(userDetails.getUsername());
            throw new org.springframework.security.authentication.CredentialsExpiredException(
                    "Sessão encerrada por segurança. Faça login novamente.");
        }
        if (uso == dev.vitor.barbearia.ProjetoBarber.security.RotacaoSessaoRegistry.ResultadoUso.REUSO_MESMO_DISPOSITIVO) {
            // Aba duplicada/restaurada com token velho ou retry tardio no mesmo dispositivo: recusa só
            // este token; o celular e as demais abas (com o token já rotacionado) continuam logados.
            throw new org.springframework.security.authentication.CredentialsExpiredException(
                    "Esta sessão foi renovada em outra aba. Faça login novamente.");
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
