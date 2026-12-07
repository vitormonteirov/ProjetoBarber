package dev.vitor.barbearia.ProjetoBarber.security;

import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
@Slf4j
public class SecurityFilter extends OncePerRequestFilter {

    static final String REFRESH_PATH = "/api/auth/refresh";

    private final TokenService tokenService;
    private final SessaoUsuarioRepository sessaoUsuarioRepository;
    private final ProblemDetailResponseWriter problemWriter;
    private final RotacaoSessaoRegistry rotacaoSessaoRegistry;

    @Autowired
    public SecurityFilter(
            TokenService tokenService,
            SessaoUsuarioRepository sessaoUsuarioRepository,
            ProblemDetailResponseWriter problemWriter,
            RotacaoSessaoRegistry rotacaoSessaoRegistry) {
        this.tokenService = tokenService;
        this.sessaoUsuarioRepository = sessaoUsuarioRepository;
        this.problemWriter = problemWriter != null ? problemWriter : ProblemDetailResponseWriter.createDefault();
        this.rotacaoSessaoRegistry = rotacaoSessaoRegistry != null ? rotacaoSessaoRegistry : new RotacaoSessaoRegistry();
    }

    public SecurityFilter(TokenService tokenService, SessaoUsuarioRepository sessaoUsuarioRepository) {
        this(tokenService, sessaoUsuarioRepository, ProblemDetailResponseWriter.createDefault(), new RotacaoSessaoRegistry());
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String token = recuperarToken(request);

        if (token != null) {
            TokenService.TokenPayload payload = tokenService.validarTokenComPayload(token);
            if (payload != null) {
                String email = payload.email();
                String normalizedEmail = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(email);
                // 1 única query (usuário + status dos perfis vinculados). Sem cache de propósito:
                // a revogação (tokenVersion/ativo) precisa valer na requisição seguinte.
                List<Object[]> rows = normalizedEmail != null
                        ? sessaoUsuarioRepository.carregarSessao(normalizedEmail)
                        : List.of();
                Object[] row = rows.isEmpty() ? null : rows.get(0);
                UsuarioModel usuario = row != null && row[0] instanceof UsuarioModel u ? u : null;

                if (usuario == null
                        || !usuario.isEnabled()
                        || !isPerfilVinculadoAtivo(usuario, row)
                        || payload.tokenVersion() != usuario.getTokenVersionSeguro()
                        // Token já trocado por outro no /refresh (rotação): o antigo deixa de valer.
                        // Exceção: no próprio POST /api/auth/refresh ele segue até o AuthController,
                        // que detecta o reuso (REUSO_DETECTADO) e revoga todas as sessões da conta.
                        // Barrá-lo aqui tornava essa detecção inalcançável: o atacante recebia 401,
                        // mas o token rotacionado que ele (ou a vítima) já obteve continuava válido.
                        || (rotacaoSessaoRegistry.isSubstituido(payload.jti()) && !isRefresh(request))) {
                    log.warn("[SECURITY FILTER] Bloqueio imediato de token pertencente a usuário inativo/revogado: {}",
                            dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.maskEmail(email));
                    SecurityContextHolder.clearContext();
                    escreverErroContaInativa(response);
                    return;
                }

                var authentication = new UsernamePasswordAuthenticationToken(
                        usuario, null, usuario.getAuthorities());
                SecurityContextHolder.getContext().setAuthentication(authentication);
                request.setAttribute(TokenService.REQUEST_ATTR_AUTH_TIME, payload.authTime());
                if (payload.jti() != null) {
                    request.setAttribute(TokenService.REQUEST_ATTR_JTI, payload.jti());
                }
                if (payload.expiresAt() != null) {
                    request.setAttribute(TokenService.REQUEST_ATTR_EXPIRES_AT, payload.expiresAt());
                }
            }
        }

        filterChain.doFilter(request, response);
    }

    static boolean isRefresh(HttpServletRequest request) {
        return "POST".equalsIgnoreCase(request.getMethod()) && REFRESH_PATH.equals(request.getRequestURI());
    }

    private static boolean isPerfilVinculadoAtivo(UsuarioModel usuario, Object[] row) {
        if (usuario.getRole() == Role.ROLE_BARBEIRO) {
            return contagem(row, 1) == 0L;
        }
        if (usuario.getRole() == Role.ROLE_CLIENTE) {
            return contagem(row, 2) == 0L;
        }
        return true;
    }

    private static long contagem(Object[] row, int idx) {
        return row.length > idx && row[idx] instanceof Number n ? n.longValue() : 0L;
    }

    private void escreverErroContaInativa(HttpServletResponse response) throws IOException {
        problemWriter.write(
                response,
                HttpStatus.UNAUTHORIZED,
                "https://barber.dev/errors/account-disabled",
                "Conta Desativada ou Sessão Revogada",
                "Sua conta foi desativada ou revogada pelo administrador. Faça login novamente ou contate a gerência.");
    }

    private String recuperarToken(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return null;
        }
        return authHeader.substring(7).trim();
    }
}
