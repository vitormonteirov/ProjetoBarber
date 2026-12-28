package dev.vitor.barbearia.ProjetoBarber.senha;

import com.jayway.jsonpath.JsonPath;
import dev.vitor.barbearia.ProjetoBarber.security.LoginAttemptService;
import dev.vitor.barbearia.ProjetoBarber.security.RateLimitingFilter;
import dev.vitor.barbearia.ProjetoBarber.security.TokenService;
import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class RedefinicaoSenhaIntegrationTest {

    @Autowired private WebApplicationContext wac;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private TokenRedefinicaoSenhaRepository tokenRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TokenService tokenService;
    @Autowired private RateLimitingFilter rateLimitingFilter;
    @Autowired private LoginAttemptService loginAttemptService;

    private MockMvc mockMvc;
    private UsuarioModel cliente;
    private UsuarioModel gestor;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(wac).apply(springSecurity()).build();
        rateLimitingFilter.resetBuckets();
        loginAttemptService.resetAll();
        tokenRepository.deleteAll();
        usuarioRepository.findByEmailIgnoreCase("cliente.senha@barber.com").ifPresent(usuarioRepository::delete);
        usuarioRepository.findByEmailIgnoreCase("gestor.senha@barber.com").ifPresent(usuarioRepository::delete);

        cliente = usuarioRepository.save(UsuarioModel.builder()
                .nome("Cliente Senha").email("cliente.senha@barber.com")
                .senha(passwordEncoder.encode("SenhaAntiga123"))
                .role(Role.ROLE_CLIENTE).ativo(true).tokenVersion(0).build());
        gestor = usuarioRepository.save(UsuarioModel.builder()
                .nome("Gestor Senha").email("gestor.senha@barber.com")
                .senha(passwordEncoder.encode("SenhaGestor123"))
                .role(Role.ROLE_GESTOR).ativo(true).tokenVersion(0).build());
    }

    private String gerarLinkComoGestor(String email) throws Exception {
        String json = mockMvc.perform(post("/api/gestor/usuarios/link-redefinicao-senha")
                        .header("Authorization", "Bearer " + tokenService.gerarToken(gestor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\"}".formatted(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.link", startsWith("http://localhost:3000/redefinir-senha#token=")))
                .andReturn().getResponse().getContentAsString();
        String link = JsonPath.read(json, "$.link");
        return link.substring(link.indexOf("#token=") + "#token=".length());
    }

    private void redefinir(String token, String novaSenha, int statusEsperado) throws Exception {
        mockMvc.perform(post("/api/auth/redefinir-senha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\": \"%s\", \"novaSenha\": \"%s\"}".formatted(token, novaSenha)))
                .andExpect(status().is(statusEsperado));
    }

    @Test
    @DisplayName("Link do Gestor redefine a senha uma única vez e revoga as sessões abertas")
    void linkDoGestorRedefineSenhaEUsoUnico() throws Exception {
        String jwtAntigo = tokenService.gerarToken(cliente);
        String token = gerarLinkComoGestor("Cliente.Senha@barber.com");

        redefinir(token, "SenhaNova12345", 204);

        // Login com a nova senha funciona; com a antiga, não
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"cliente.senha@barber.com\", \"senha\": \"SenhaNova12345\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"cliente.senha@barber.com\", \"senha\": \"SenhaAntiga123\"}"))
                .andExpect(status().isUnauthorized());

        // Sessão aberta antes da redefinição foi revogada
        mockMvc.perform(post("/api/auth/refresh").header("Authorization", "Bearer " + jwtAntigo))
                .andExpect(status().isUnauthorized());

        // Link não pode ser reutilizado
        redefinir(token, "OutraSenha12345", 400);
    }

    private ResultActions login(String email, String senha) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"senha\": \"%s\"}".formatted(email, senha)));
    }

    @Test
    @DisplayName("5ª senha errada inicia espera (429 + Retry-After) e redefinir a senha libera o login na hora")
    void redefinirSenhaEncerraEsperaDeLogin() throws Exception {
        String email = "cliente.senha@barber.com";
        for (int i = 0; i < 4; i++) {
            login(email, "SenhaErrada123").andExpect(status().isUnauthorized());
        }
        login(email, "SenhaErrada123")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.type").value("https://barber.dev/errors/login-throttled"))
                .andExpect(jsonPath("$.retryAfterSeconds").isNumber());
        login(email, "SenhaAntiga123").andExpect(status().isTooManyRequests());

        redefinir(gerarLinkComoGestor(email), "SenhaNova12345", 204);

        login(email, "SenhaNova12345").andExpect(status().isOk());
    }

    @Test
    @DisplayName("Espera de login é idêntica para e-mail sem cadastro (não revela quem tem conta)")
    void esperaDeLoginNaoRevelaConta() throws Exception {
        for (int i = 0; i < 4; i++) {
            login("ninguem@barber.com", "SenhaErrada123").andExpect(status().isUnauthorized());
        }
        login("ninguem@barber.com", "SenhaErrada123")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.type").value("https://barber.dev/errors/login-throttled"));
    }

    @Test
    @DisplayName("Link expirado, inválido ou substituído por um mais novo é rejeitado")
    void linkExpiradoOuSubstituidoRejeitado() throws Exception {
        String primeiro = gerarLinkComoGestor("cliente.senha@barber.com");
        String segundo = gerarLinkComoGestor("cliente.senha@barber.com");

        redefinir(primeiro, "SenhaNova12345", 400);   // substituído pelo segundo
        redefinir("token-inexistente", "SenhaNova12345", 400);

        TokenRedefinicaoSenhaModel registro = tokenRepository
                .findByTokenHash(RedefinicaoSenhaService.hash(segundo)).orElseThrow();
        registro.setExpiraEm(LocalDateTime.now().minusMinutes(1));
        tokenRepository.save(registro);
        redefinir(segundo, "SenhaNova12345", 400);     // expirado

        UsuarioModel recarregado = usuarioRepository.findById(cliente.getId()).orElseThrow();
        assertTrue(passwordEncoder.matches("SenhaAntiga123", recarregado.getSenha()));
    }

    @Test
    @DisplayName("Esqueci minha senha responde igual para e-mail existente e inexistente e limita solicitações")
    void esqueciSenhaNaoRevelaContaELimitaSolicitacoes() throws Exception {
        mockMvc.perform(post("/api/auth/esqueci-senha").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"ninguem@barber.com\"}"))
                .andExpect(status().isAccepted());
        assertEquals(0, tokenRepository.count());

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/esqueci-senha").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\": \"cliente.senha@barber.com\"}"))
                    .andExpect(status().isAccepted());
        }
        // Máximo de 3 links por hora por conta (evita inundar a caixa de e-mail)
        assertEquals(3, tokenRepository.count());
    }

    @Test
    @DisplayName("Gestor não gera link para conta de Gestor nem para e-mail inexistente; cliente não acessa o endpoint")
    void gestorNaoGeraLinkParaGestor() throws Exception {
        mockMvc.perform(post("/api/gestor/usuarios/link-redefinicao-senha")
                        .header("Authorization", "Bearer " + tokenService.gerarToken(gestor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"gestor.senha@barber.com\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/gestor/usuarios/link-redefinicao-senha")
                        .header("Authorization", "Bearer " + tokenService.gerarToken(gestor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"ninguem@barber.com\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/gestor/usuarios/link-redefinicao-senha")
                        .header("Authorization", "Bearer " + tokenService.gerarToken(cliente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"cliente.senha@barber.com\"}"))
                .andExpect(status().isForbidden());

        redefinir("x", "curta", 400); // validação de tamanho da senha
    }
}
