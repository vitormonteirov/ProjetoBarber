package dev.vitor.barbearia.ProjetoBarber.security;

import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroDTO;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroModel;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroService;
import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Properties;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class P0LgpdSecurityRegressionTest {

    @Autowired
    private WebApplicationContext wac;

    @Autowired
    private BarbeiroService barbeiroService;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private RateLimitingFilter rateLimitingFilter;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(wac)
                .apply(springSecurity())
                .build();
        rateLimitingFilter.resetBuckets();
    }

    @Test
    @DisplayName("P0-1: GET /api/barbeiros e /api/barbeiros/{id} não devem vazar email, telefone nem comissão")
    void publicBarberEndpointsNaoDevemVazarDadosPessoaisNemComissao() throws Exception {
        String emailUnico = "barbeiro.lgpd.p0@barber.com";
        String telefoneUnico = "11988887777";
        BarbeiroModel barbeiro = barbeiroService.criar(
                new BarbeiroDTO("Barbeiro LGPD P0", emailUnico, telefoneUnico));

        mockMvc.perform(get("/api/barbeiros"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Barbeiro LGPD P0")))
                .andExpect(content().string(not(containsString(emailUnico))))
                .andExpect(content().string(not(containsString(telefoneUnico))))
                .andExpect(content().string(not(containsString("percentualComissao"))));

        mockMvc.perform(get("/api/barbeiros/" + barbeiro.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Barbeiro LGPD P0")))
                .andExpect(content().string(not(containsString(emailUnico))))
                .andExpect(content().string(not(containsString(telefoneUnico))))
                .andExpect(content().string(not(containsString("percentualComissao"))));
    }

    @Test
    @DisplayName("P0-1: GET /api/gestor/barbeiros deve exigir ROLE_GESTOR e retornar dados completos ao Gestor")
    void gestorBarbeirosEndpointDeveExigirRoleGestor() throws Exception {
        String emailBarbeiro = "barbeiro.gestor.p0@barber.com";
        String telefoneBarbeiro = "11977778888";
        barbeiroService.criar(new BarbeiroDTO("Barbeiro Equipe P0", emailBarbeiro, telefoneBarbeiro));

        UsuarioModel cliente = usuarioRepository.save(UsuarioModel.builder()
                .nome("Cliente P0")
                .email("cliente.p0.rbac@barber.com")
                .senha("hash")
                .role(Role.ROLE_CLIENTE)
                .ativo(true)
                .build());

        UsuarioModel gestor = usuarioRepository.save(UsuarioModel.builder()
                .nome("Gestor P0")
                .email("gestor.p0.rbac@barber.com")
                .senha("hash")
                .role(Role.ROLE_GESTOR)
                .ativo(true)
                .build());

        // Anônimo bloqueado
        mockMvc.perform(get("/api/gestor/barbeiros"))
                .andExpect(status().is4xxClientError());

        // Cliente bloqueado (403)
        mockMvc.perform(get("/api/gestor/barbeiros")
                        .header("Authorization", "Bearer " + tokenService.gerarToken(cliente)))
                .andExpect(status().isForbidden());

        // Gestor autorizado e recebe email, telefone e percentualComissao
        mockMvc.perform(get("/api/gestor/barbeiros")
                        .header("Authorization", "Bearer " + tokenService.gerarToken(gestor)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(emailBarbeiro)))
                .andExpect(content().string(containsString(telefoneBarbeiro)))
                .andExpect(content().string(containsString("percentualComissao")));
    }

    @Test
    @DisplayName("P0-2 & P0-3: application-prod.properties deve desabilitar Swagger por padrão e não conter segredos hardcoded")
    void prodPropertiesDeveDesabilitarSwaggerESemSegredosPadrao() throws Exception {
        var prodProps = new Properties();
        try (var in = getClass().getClassLoader().getResourceAsStream("application-prod.properties")) {
            assertNotNull(in);
            prodProps.load(in);
        }
        assertEquals("${SWAGGER_ENABLED:false}", prodProps.getProperty("springdoc.api-docs.enabled"));
        assertEquals("${SWAGGER_ENABLED:false}", prodProps.getProperty("springdoc.swagger-ui.enabled"));
        assertEquals("${JWT_SECRET}", prodProps.getProperty("api.security.token.secret"));
        assertEquals("${DB_PASSWORD}", prodProps.getProperty("spring.datasource.password"));
    }

    @Test
    @DisplayName("P0-3: Endpoints Swagger/OpenAPI devem estar bloqueados quando desabilitados")
    void swaggerEndpointsDevemSerBloqueadosQuandoDesabilitados() throws Exception {
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is4xxClientError());
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("P0-4: RateLimitingFilter deve isolar buckets por IP real quando requisição vem do proxy confiável Next.js/Docker")
    void rateLimitingDeveIsolarBucketsPorClienteAtrasDeProxyConfiavel() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        String nextJsContainerIp = "172.18.0.5";

        // Cliente A esgota 15 tentativas de auth atrás do proxy Next.js
        for (int i = 1; i <= 15; i++) {
            MockHttpServletRequest reqA = new MockHttpServletRequest("POST", "/api/auth/login");
            reqA.setRemoteAddr(nextJsContainerIp);
            reqA.addHeader("X-Forwarded-For", "203.0.113.10");
            MockHttpServletResponse resA = new MockHttpServletResponse();
            rateLimitingFilter.doFilter(reqA, resA, chain);
            assertEquals(200, resA.getStatus(), "Cliente A req #" + i + " deveria passar");
        }

        // 16ª tentativa do Cliente A deve ser bloqueada (mesmo se tentar forjar IP à esquerda do X-Forwarded-For)
        MockHttpServletRequest reqABlocked = new MockHttpServletRequest("POST", "/api/auth/login");
        reqABlocked.setRemoteAddr(nextJsContainerIp);
        reqABlocked.addHeader("X-Forwarded-For", "198.51.100.99, 203.0.113.10");
        MockHttpServletResponse resABlocked = new MockHttpServletResponse();
        rateLimitingFilter.doFilter(reqABlocked, resABlocked, chain);
        assertEquals(429, resABlocked.getStatus(), "Cliente A deve ser bloqueado pelo IP rightmost não-confiável");

        // Cliente B atrás do mesmo proxy Next.js não deve ser afetado pelo bloqueio do Cliente A
        MockHttpServletRequest reqB = new MockHttpServletRequest("POST", "/api/auth/login");
        reqB.setRemoteAddr(nextJsContainerIp);
        reqB.addHeader("X-Forwarded-For", "203.0.113.11");
        MockHttpServletResponse resB = new MockHttpServletResponse();
        rateLimitingFilter.doFilter(reqB, resB, chain);
        assertEquals(200, resB.getStatus(), "Cliente B deve ter bucket independente atrás do proxy Next.js");
    }
}
