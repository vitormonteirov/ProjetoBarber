package dev.vitor.barbearia.ProjetoBarber.security;

import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RotacaoSessaoRegistryTest {

    private static final String SECRET = "chave-de-teste-com-mais-de-32-bytes-para-hs256!!";

    /** Relógio ajustável para simular a passagem do tempo sem sleep. */
    private static final class RelogioMutavel extends Clock {
        private Instant agora = Instant.parse("2026-06-15T12:00:00Z");

        void avancar(Duration d) {
            agora = agora.plus(d);
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return agora; }
    }

    @Test
    @DisplayName("Primeiro refresh é aceito; repetição dentro da tolerância é tolerada (abas duplicadas)")
    void primeiroUsoEToleranciaAbasDuplicadas() {
        RelogioMutavel relogio = new RelogioMutavel();
        RotacaoSessaoRegistry registry = new RotacaoSessaoRegistry(relogio);
        Instant exp = relogio.instant().plus(Duration.ofHours(8));

        assertEquals(RotacaoSessaoRegistry.ResultadoUso.PRIMEIRO_USO, registry.registrarUso("jti-1", exp));
        relogio.avancar(Duration.ofSeconds(10));
        assertEquals(RotacaoSessaoRegistry.ResultadoUso.REUSO_TOLERADO, registry.registrarUso("jti-1", exp));
        assertFalse(registry.isSubstituido("jti-1"), "Token antigo ainda vale durante a janela de tolerância");
    }

    @Test
    @DisplayName("Reuso após a tolerância é detectado e o token antigo deixa de ser aceito")
    void reusoForaDaToleranciaEDetectado() {
        RelogioMutavel relogio = new RelogioMutavel();
        RotacaoSessaoRegistry registry = new RotacaoSessaoRegistry(relogio);
        Instant exp = relogio.instant().plus(Duration.ofHours(8));

        registry.registrarUso("jti-2", exp);
        relogio.avancar(RotacaoSessaoRegistry.JANELA_TOLERANCIA.plusSeconds(1));

        assertTrue(registry.isSubstituido("jti-2"));
        assertEquals(RotacaoSessaoRegistry.ResultadoUso.REUSO_DETECTADO, registry.registrarUso("jti-2", exp));
    }

    @Test
    @DisplayName("Tokens legados sem jti não são afetados pela rotação")
    void tokenSemJtiNaoEAfetado() {
        RotacaoSessaoRegistry registry = new RotacaoSessaoRegistry();
        assertEquals(RotacaoSessaoRegistry.ResultadoUso.PRIMEIRO_USO, registry.registrarUso(null, null));
        assertEquals(RotacaoSessaoRegistry.ResultadoUso.PRIMEIRO_USO, registry.registrarUso(null, null));
        assertFalse(registry.isSubstituido(null));
    }

    @Test
    @DisplayName("SecurityFilter recusa (401) um token já substituído no refresh")
    void securityFilterRecusaTokenSubstituido() throws Exception {
        RelogioMutavel relogio = new RelogioMutavel();
        TokenService tokenService = new TokenService(SECRET, "ProjetoBarber-API", 8, 14, relogio);
        RotacaoSessaoRegistry registry = new RotacaoSessaoRegistry(relogio);
        SessaoUsuarioRepository sessaoRepository = mock(SessaoUsuarioRepository.class);
        SecurityFilter filter = new SecurityFilter(
                tokenService, sessaoRepository, ProblemDetailResponseWriter.createDefault(), registry);

        UsuarioModel usuario = UsuarioModel.builder()
                .id(1L).nome("Cliente").email("cliente@barber.com")
                .role(Role.ROLE_CLIENTE).ativo(true).tokenVersion(0).build();
        when(sessaoRepository.carregarSessao("cliente@barber.com"))
                .thenReturn(Collections.singletonList(new Object[]{usuario, 0L, 0L}));

        String jwt = tokenService.gerarToken(usuario);
        TokenService.TokenPayload payload = tokenService.validarTokenComPayload(jwt);
        assertNotNull(payload.jti());

        // Antes da rotação: aceito
        FilterChain chainOk = mock(FilterChain.class);
        MockHttpServletRequest req1 = new MockHttpServletRequest("GET", "/api/agendamentos/meus-agendamentos");
        req1.addHeader("Authorization", "Bearer " + jwt);
        filter.doFilter(req1, new MockHttpServletResponse(), chainOk);
        verify(chainOk).doFilter(any(), any());
        assertEquals(payload.jti(), req1.getAttribute(TokenService.REQUEST_ATTR_JTI));

        // Refresh consome o token; passada a tolerância, o antigo é recusado
        registry.registrarUso(payload.jti(), payload.expiresAt());
        relogio.avancar(RotacaoSessaoRegistry.JANELA_TOLERANCIA.plusSeconds(1));

        FilterChain chainBloqueada = mock(FilterChain.class);
        MockHttpServletRequest req2 = new MockHttpServletRequest("GET", "/api/agendamentos/meus-agendamentos");
        req2.addHeader("Authorization", "Bearer " + jwt);
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(req2, res2, chainBloqueada);

        assertEquals(401, res2.getStatus());
        verify(chainBloqueada, never()).doFilter(any(), any());
    }

    @Test
    @DisplayName("SecurityFilter deixa o token substituído chegar ao /refresh para a detecção de reuso revogar as sessões")
    void securityFilterEncaminhaTokenSubstituidoAoRefresh() throws Exception {
        RelogioMutavel relogio = new RelogioMutavel();
        TokenService tokenService = new TokenService(SECRET, "ProjetoBarber-API", 8, 14, relogio);
        RotacaoSessaoRegistry registry = new RotacaoSessaoRegistry(relogio);
        SessaoUsuarioRepository sessaoRepository = mock(SessaoUsuarioRepository.class);
        SecurityFilter filter = new SecurityFilter(
                tokenService, sessaoRepository, ProblemDetailResponseWriter.createDefault(), registry);

        UsuarioModel usuario = UsuarioModel.builder()
                .id(1L).nome("Cliente").email("cliente@barber.com")
                .role(Role.ROLE_CLIENTE).ativo(true).tokenVersion(0).build();
        when(sessaoRepository.carregarSessao("cliente@barber.com"))
                .thenReturn(Collections.singletonList(new Object[]{usuario, 0L, 0L}));

        String jwt = tokenService.gerarToken(usuario);
        TokenService.TokenPayload payload = tokenService.validarTokenComPayload(jwt);
        registry.registrarUso(payload.jti(), payload.expiresAt());
        relogio.avancar(RotacaoSessaoRegistry.JANELA_TOLERANCIA.plusSeconds(1));

        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest req = new MockHttpServletRequest("POST", SecurityFilter.REFRESH_PATH);
        req.addHeader("Authorization", "Bearer " + jwt);
        filter.doFilter(req, new MockHttpServletResponse(), chain);

        verify(chain).doFilter(any(), any());
        assertEquals(payload.jti(), req.getAttribute(TokenService.REQUEST_ATTR_JTI));
        // O AuthController então classifica como reuso e revoga as sessões da conta
        assertEquals(RotacaoSessaoRegistry.ResultadoUso.REUSO_DETECTADO,
                registry.registrarUso(payload.jti(), payload.expiresAt()));

        // Um GET comum com o mesmo token continua barrado
        MockHttpServletResponse resGet = new MockHttpServletResponse();
        MockHttpServletRequest reqGet = new MockHttpServletRequest("GET", "/api/clientes/me");
        reqGet.addHeader("Authorization", "Bearer " + jwt);
        filter.doFilter(reqGet, resGet, mock(FilterChain.class));
        assertEquals(401, resGet.getStatus());
    }

    @Test
    @DisplayName("Reuso do MESMO dispositivo (aba duplicada) só recusa o token; de OUTRO dispositivo revoga tudo")
    void reusoDistingueMesmoDispositivoDeOutro() {
        RelogioMutavel relogio = new RelogioMutavel();
        RotacaoSessaoRegistry registry = new RotacaoSessaoRegistry(relogio);
        Instant exp = relogio.instant().plus(Duration.ofHours(8));

        registry.registrarUso("jti-a", exp, "disp-1");
        relogio.avancar(RotacaoSessaoRegistry.JANELA_TOLERANCIA.plusSeconds(1));
        assertEquals(RotacaoSessaoRegistry.ResultadoUso.REUSO_MESMO_DISPOSITIVO,
                registry.registrarUso("jti-a", exp, "disp-1"));
        assertEquals(RotacaoSessaoRegistry.ResultadoUso.REUSO_DETECTADO,
                registry.registrarUso("jti-a", exp, "disp-2"));

        // Sem impressão registrada, todo reuso fora da tolerância continua tratado como vazamento
        registry.registrarUso("jti-b", exp);
        relogio.avancar(RotacaoSessaoRegistry.JANELA_TOLERANCIA.plusSeconds(1));
        assertEquals(RotacaoSessaoRegistry.ResultadoUso.REUSO_DETECTADO,
                registry.registrarUso("jti-b", exp, null));
    }

    @Test
    @DisplayName("Impressão do dispositivo usa o IP resolvido pelo RateLimitingFilter + User-Agent, sem dado em claro")
    void impressaoDispositivoUsaIpResolvidoEUserAgent() {
        MockHttpServletRequest a = new MockHttpServletRequest("POST", "/api/auth/refresh");
        a.setAttribute(RateLimitingFilter.CLIENT_IP_ATTRIBUTE, "203.0.113.5");
        a.addHeader("User-Agent", "Chrome");
        MockHttpServletRequest b = new MockHttpServletRequest("POST", "/api/auth/refresh");
        b.setAttribute(RateLimitingFilter.CLIENT_IP_ATTRIBUTE, "203.0.113.5");
        b.addHeader("User-Agent", "Chrome");
        MockHttpServletRequest c = new MockHttpServletRequest("POST", "/api/auth/refresh");
        c.setAttribute(RateLimitingFilter.CLIENT_IP_ATTRIBUTE, "198.51.100.9");
        c.addHeader("User-Agent", "Chrome");

        String ia = RotacaoSessaoRegistry.impressaoDispositivo(a);
        assertEquals(ia, RotacaoSessaoRegistry.impressaoDispositivo(b));
        assertNotEquals(ia, RotacaoSessaoRegistry.impressaoDispositivo(c));
        assertFalse(ia.contains("203.0.113.5"));
    }

    @Test
    @DisplayName("Registro de rotação permanece limitado mesmo com refresh em loop (sem nada expirado)")
    void registroPermaneceLimitado() {
        RelogioMutavel relogio = new RelogioMutavel();
        RotacaoSessaoRegistry registry = new RotacaoSessaoRegistry(relogio);
        Instant exp = relogio.instant().plus(Duration.ofHours(8));
        int total = RotacaoSessaoRegistry.MAX_ENTRADAS + 6_000;
        for (int i = 0; i < total; i++) {
            if (i % 1_000 == 0) {
                relogio.avancar(Duration.ofMillis(1));
            }
            registry.registrarUso("jti-" + i, exp, "disp");
        }
        assertTrue(registry.tamanho() <= RotacaoSessaoRegistry.MAX_ENTRADAS,
                "Tamanho " + registry.tamanho() + " passou do limite");
        // O mais recente continua rastreado (a evicção descarta os mais antigos)
        assertEquals(RotacaoSessaoRegistry.ResultadoUso.REUSO_TOLERADO,
                registry.registrarUso("jti-" + (total - 1), exp, "disp"));
    }
}
