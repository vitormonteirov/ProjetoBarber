package dev.vitor.barbearia.ProjetoBarber.security;

import dev.vitor.barbearia.ProjetoBarber.auth.AlterarSenhaDTO;
import dev.vitor.barbearia.ProjetoBarber.auth.AuthService;
import dev.vitor.barbearia.ProjetoBarber.auth.RegistroDTO;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteService;
import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.GlobalExceptionHandler;
import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AppSecHardeningUnitTest {

    private static final String TEST_SECRET = "TestSecret_AppSecHardening_Unit_32BytesMin!2026";

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("TokenService preserva auth_time na renovação e aplica idade máxima de sessão (14 dias)")
    void tokenServicePreservaAuthTimeEAplicaIdadeMaximaDeSessao() {
        TokenService tokenService = new TokenService(TEST_SECRET, "ProjetoBarber-API", 8);
        UsuarioModel usuario = UsuarioModel.builder()
                .id(11L).nome("Cliente").email("sessao@barber.com").senha("$2a$10$hash")
                .role(Role.ROLE_CLIENTE).ativo(true).tokenVersion(0).build();

        java.time.Instant loginOriginal = java.time.Instant.now().minus(java.time.Duration.ofDays(5));
        String renovado = tokenService.gerarToken(usuario, loginOriginal);
        TokenService.TokenPayload payload = tokenService.validarTokenComPayload(renovado);

        assertNotNull(payload);
        assertEquals(loginOriginal.getEpochSecond(), payload.authTime().getEpochSecond());
        assertFalse(tokenService.sessaoExcedeuIdadeMaxima(payload.authTime()));
        assertTrue(tokenService.sessaoExcedeuIdadeMaxima(java.time.Instant.now().minus(java.time.Duration.ofDays(15))));
        assertTrue(tokenService.sessaoExcedeuIdadeMaxima(null));

        // Login novo: auth_time ~ agora
        TokenService.TokenPayload novo = tokenService.validarTokenComPayload(tokenService.gerarToken(usuario));
        assertNotNull(novo);
        assertTrue(java.time.Duration.between(novo.authTime(), java.time.Instant.now()).abs().toSeconds() < 5);
    }

    @Test
    @DisplayName("TokenService gera JWT HS256 com jti e tokenVersion (tv) e SecurityFilter revoga imediatamente após incremento")
    void jwtRevogacaoImediataPorTokenVersion() throws Exception {
        TokenService tokenService = new TokenService(TEST_SECRET, "ProjetoBarber-API", 8);
        SessaoUsuarioRepository sessaoRepository = mock(SessaoUsuarioRepository.class);
        SecurityFilter securityFilter = new SecurityFilter(tokenService, sessaoRepository);

        UsuarioModel usuario = UsuarioModel.builder()
                .id(10L)
                .nome("Cliente Teste")
                .email("cliente@barber.com")
                .senha("$2a$10$hash")
                .role(Role.ROLE_CLIENTE)
                .ativo(true)
                .tokenVersion(0)
                .build();

        String jwt = tokenService.gerarToken(usuario);
        TokenService.TokenPayload payload = tokenService.validarTokenComPayload(jwt);
        assertNotNull(payload);
        assertEquals("cliente@barber.com", payload.email());
        assertEquals(0, payload.tokenVersion());

        // Simula alteração de senha ou logout: tokenVersion incrementa para 1 no banco
        usuario.incrementarTokenVersion();
        assertEquals(1, usuario.getTokenVersionSeguro());
        when(sessaoRepository.carregarSessao("cliente@barber.com"))
                .thenReturn(java.util.Collections.singletonList(new Object[]{usuario, 0L, 0L}));

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/agendamentos/meus");
        req.addHeader("Authorization", "Bearer " + jwt);
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        securityFilter.doFilter(req, res, chain);

        assertEquals(401, res.getStatus());
        assertTrue(res.getContentAsString().contains("Sua sessão foi encerrada"));
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    @DisplayName("RequestSizeLimitFilter bloqueia payload JSON acima do limite com HTTP 413 (Content-Length e chunked)")
    void requestSizeLimitFilterBloqueiaPayloadGrande() throws Exception {
        RequestSizeLimitFilter filter = new RequestSizeLimitFilter();
        ReflectionTestUtils.setField(filter, "maxRequestBodyBytes", 1024L);

        // Caso 1: Content-Length > 1024 bytes
        MockHttpServletRequest reqHeader = new MockHttpServletRequest("POST", "/api/auth/login");
        byte[] oversized = new byte[2048];
        reqHeader.setContent(oversized);
        MockHttpServletResponse resHeader = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(reqHeader, resHeader, chain);

        assertEquals(413, resHeader.getStatus());
        assertTrue(resHeader.getContentAsString().contains("payload-too-large"));
        verify(chain, never()).doFilter(any(), any());

        // Caso 2: Stream sem Content-Length (simula Transfer-Encoding: chunked)
        MockHttpServletRequest reqChunked = new MockHttpServletRequest("POST", "/api/auth/login") {
            @Override
            public long getContentLengthLong() {
                return -1L;
            }
        };
        reqChunked.setContent(oversized);
        MockHttpServletResponse resChunked = new MockHttpServletResponse();

        filter.doFilter(reqChunked, resChunked, (request, response) -> {
            request.getInputStream().readAllBytes();
        });

        assertEquals(413, resChunked.getStatus());
    }

    @Test
    @DisplayName("RateLimitingFilter exige X-Internal-Proxy-Secret válido antes de confiar em X-Forwarded-For")
    void rateLimitingFilterValidaInternalProxySecret() throws Exception {
        RateLimitingFilter filter = new RateLimitingFilter();
        ReflectionTestUtils.setField(filter, "enabled", true);
        ReflectionTestUtils.setField(filter, "authLimitPerMinute", 2);
        ReflectionTestUtils.setField(filter, "apiLimitPerMinute", 10);
        ReflectionTestUtils.setField(filter, "trustForwardedHeaders", true);
        ReflectionTestUtils.setField(filter, "proxySecret", "proxy-secret-super-forte-32-bytes-min!");

        FilterChain chain = mock(FilterChain.class);

        // Sem segredo: ignora X-Forwarded-For e agrupa pelo IP do container 172.18.0.5
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr("172.18.0.5");
            req.addHeader("X-Forwarded-For", "198.51.100." + (i + 1));
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, chain);
            assertEquals(200, res.getStatus());
        }
        MockHttpServletRequest reqBlocked = new MockHttpServletRequest("POST", "/api/auth/login");
        reqBlocked.setRemoteAddr("172.18.0.5");
        reqBlocked.addHeader("X-Forwarded-For", "198.51.100.99");
        MockHttpServletResponse resBlocked = new MockHttpServletResponse();
        filter.doFilter(reqBlocked, resBlocked, chain);
        assertEquals(429, resBlocked.getStatus());

        // Com segredo válido: isola por IP real do cliente
        MockHttpServletRequest reqTrusted = new MockHttpServletRequest("POST", "/api/auth/login");
        reqTrusted.setRemoteAddr("172.18.0.5");
        reqTrusted.addHeader("X-Forwarded-For", "203.0.113.55");
        reqTrusted.addHeader(RateLimitingFilter.INTERNAL_PROXY_SECRET_HEADER, "proxy-secret-super-forte-32-bytes-min!");
        MockHttpServletResponse resTrusted = new MockHttpServletResponse();
        filter.doFilter(reqTrusted, resTrusted, chain);
        assertEquals(200, resTrusted.getStatus());
    }

    @Test
    @DisplayName("RateLimitingFilter: refresh, logout e OPTIONS não consomem a cota estrita de credenciais")
    void rateLimitingFilterSoContaRotasDeCredencialNaCotaEstrita() throws Exception {
        RateLimitingFilter filter = new RateLimitingFilter();
        ReflectionTestUtils.setField(filter, "enabled", true);
        ReflectionTestUtils.setField(filter, "authLimitPerMinute", 2);
        ReflectionTestUtils.setField(filter, "apiLimitPerMinute", 100);
        ReflectionTestUtils.setField(filter, "trustForwardedHeaders", false);
        ReflectionTestUtils.setField(filter, "proxySecret", "");
        FilterChain chain = mock(FilterChain.class);

        for (String[] rota : new String[][] {
                {"POST", "/api/auth/refresh"}, {"POST", "/api/auth/logout"}, {"OPTIONS", "/api/auth/login"},
                {"POST", "/api/auth/refresh"}, {"POST", "/api/auth/logout"}, {"OPTIONS", "/api/auth/login"}}) {
            MockHttpServletRequest req = new MockHttpServletRequest(rota[0], rota[1]);
            req.setRemoteAddr("203.0.113.10");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, chain);
            assertEquals(200, res.getStatus(), rota[0] + " " + rota[1]);
        }

        // A cota de login (2/min) continua intacta e é aplicada normalmente
        int[] esperado = {200, 200, 429};
        for (int status : esperado) {
            MockHttpServletRequest login = new MockHttpServletRequest("POST", "/api/auth/login");
            login.setRemoteAddr("203.0.113.10");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(login, res, chain);
            assertEquals(status, res.getStatus());
        }
        assertTrue(RateLimitingFilter.isCredentialRoute("/api/auth/registrar/"));
        assertFalse(RateLimitingFilter.isCredentialRoute("/api/auth/refresh"));
    }

    @Test
    @DisplayName("GlobalExceptionHandler trata 4xx corretamente, oculta detalhes SQL em 409/500 e suporta ObjectError")
    void globalExceptionHandlerNaoVazaDetalhesInternos() throws Exception {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        var webReq = new org.springframework.web.context.request.ServletWebRequest(
                new MockHttpServletRequest("POST", "/api/clientes"));

        // JSON malformado -> 400 genérico via ResponseEntityExceptionHandler
        var parseEx = new HttpMessageNotReadableException(
                "Unexpected character at line 1",
                new MockHttpInputMessage("{}".getBytes(StandardCharsets.UTF_8)));
        ProblemDetail badJson = (ProblemDetail) handler.handleException(parseEx, webReq).getBody();
        assertNotNull(badJson);
        assertEquals(400, badJson.getStatus());
        assertFalse(badJson.getDetail().contains("Unexpected character"));

        // DataIntegrityViolationException -> 409 sem expor nome de constraint/SQL
        var dbEx = new DataIntegrityViolationException("ERROR: duplicate key value violates unique constraint uq_usuario_email_lower");
        ProblemDetail conflict = handler.handleDataIntegrityViolation(dbEx);
        assertEquals(409, conflict.getStatus());
        assertFalse(conflict.getDetail().contains("uq_usuario_email_lower"));

        // MethodArgumentNotValidException com ObjectError (não-FieldError) não deve lançar ClassCastException
        var bindingResult = new BeanPropertyBindingResult(new Object(), "dto");
        bindingResult.addError(new ObjectError("dto", "Erro de validação global"));
        var validationEx = new MethodArgumentNotValidException(null, bindingResult);
        ProblemDetail validationProblem = (ProblemDetail) handler.handleException(validationEx, webReq).getBody();
        assertNotNull(validationProblem);
        assertEquals(400, validationProblem.getStatus());
        assertNotNull(validationProblem.getProperties());
        assertTrue(validationProblem.getProperties().get("errors").toString().contains("Erro de validação global"));

        // Exception genérica -> 500 sem mensagem interna
        ProblemDetail internal = handler.handleGenericException(
                new RuntimeException("SELECT * FROM usuario WHERE senha = ..."),
                new MockHttpServletRequest("GET", "/api/clientes"));
        assertEquals(500, internal.getStatus());
        assertFalse(internal.getDetail().contains("SELECT"));
    }

    @Test
    @DisplayName("AuthService normaliza e-mail (bloqueia colisão por case) e incrementa tokenVersion ao alterar senha ou fazer logout")
    void authServicePrevineColisaoCaseEmailERevogaSessoes() {
        UsuarioRepository usuarioRepository = mock(UsuarioRepository.class);
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
        TokenService tokenService = new TokenService(TEST_SECRET, "ProjetoBarber-API", 8);
        ClienteService clienteService = mock(ClienteService.class);

        AuthService authService = new AuthService(
                usuarioRepository, passwordEncoder, authenticationManager, tokenService, clienteService);

        when(usuarioRepository.existsByEmailIgnoreCase("vitima@barber.com")).thenReturn(true);

        assertThrows(dev.vitor.barbearia.ProjetoBarber.exceptions.ConflictException.class, () ->
                authService.registrar(new RegistroDTO("Atacante", "  VITIMA@Barber.COM ", "SenhaForte123", "11999998888")));

        // Alterar senha e logout incrementam tokenVersion
        UsuarioModel user = UsuarioModel.builder()
                .id(1L)
                .nome("Vitima")
                .email("vitima@barber.com")
                .senha(passwordEncoder.encode("SenhaAntiga123"))
                .role(Role.ROLE_CLIENTE)
                .ativo(true)
                .tokenVersion(0)
                .build();
        when(usuarioRepository.findByEmailIgnoreCase("vitima@barber.com")).thenReturn(Optional.of(user));

        authService.alterarSenha("VITIMA@barber.com", new AlterarSenhaDTO("SenhaAntiga123", "NovaSenhaForte123"));
        assertEquals(1, user.getTokenVersionSeguro());

        authService.revogarSessoes("vitima@barber.com");
        assertEquals(2, user.getTokenVersionSeguro());
    }

    @Test
    @DisplayName("SecurityFilter deve retornar 401 ProblemDetail RFC 7807 contendo correlationId do MDC para token revogado")
    void securityFilterDeveIncluirCorrelationIdNaResposta401() throws Exception {
        TokenService tokenService = new TokenService(TEST_SECRET, "ProjetoBarber-API", 8);
        SessaoUsuarioRepository sessaoRepository = mock(SessaoUsuarioRepository.class);

        UsuarioModel usuarioRevogado = UsuarioModel.builder()
                .id(1L)
                .nome("Cliente")
                .email("revogado@barber.com")
                .role(Role.ROLE_CLIENTE)
                .ativo(true)
                .tokenVersion(2)
                .build();
        UsuarioModel usuarioVersaoAntiga = UsuarioModel.builder()
                .id(1L)
                .nome("Cliente")
                .email("revogado@barber.com")
                .role(Role.ROLE_CLIENTE)
                .ativo(true)
                .tokenVersion(0)
                .build();
        String tokenAntigo = tokenService.gerarToken(usuarioVersaoAntiga);
        when(sessaoRepository.carregarSessao("revogado@barber.com"))
                .thenReturn(java.util.Collections.singletonList(new Object[]{usuarioRevogado, 0L, 0L}));

        SecurityFilter filter = new SecurityFilter(tokenService, sessaoRepository);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/agendamentos/meus-agendamentos");
        request.addHeader("Authorization", "Bearer " + tokenAntigo);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        org.slf4j.MDC.put(dev.vitor.barbearia.ProjetoBarber.config.CorrelationIdFilter.MDC_CORRELATION_ID_KEY, "corr-test-401");
        try {
            filter.doFilter(request, response, chain);
        } finally {
            org.slf4j.MDC.clear();
        }

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentType().startsWith("application/problem+json"));
        String body = response.getContentAsString();
        assertTrue(body.contains("\"status\":401"));
        assertTrue(body.contains("\"correlationId\":\"corr-test-401\""));
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    @DisplayName("SecurityUtils normaliza e mascara e-mails sem expor PII completa em logs")
    void securityUtilsNormalizaEMascaraEmails() {
        assertEquals("cliente@barber.com", SecurityUtils.normalizeEmail("  ClIeNtE@Barber.COM "));
        assertNull(SecurityUtils.normalizeEmail("   "));
        assertEquals("cl***@barber.com", SecurityUtils.maskEmail("cliente@barber.com"));
        assertEquals("***@b.com", SecurityUtils.maskEmail("a@b.com"));
        assertEquals("[vazio]", SecurityUtils.maskEmail(null));
    }
}
