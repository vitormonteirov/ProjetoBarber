package dev.vitor.barbearia.ProjetoBarber.cliente;

import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoRepository;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoRepository;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class ClienteControllerSecurityIntegrationTest {

    @Autowired
    private WebApplicationContext wac;

    @Autowired
    private AtendimentoHistoricoRepository historicoRepository;

    @Autowired
    private AgendamentoRepository agendamentoRepository;

    @Autowired
    private ClienteRepository clienteRepository;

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
        historicoRepository.deleteAll();
        agendamentoRepository.deleteAll();
        clienteRepository.deleteAll();
        usuarioRepository.deleteAll();
    }

    @Test
    @DisplayName("Deve validar titularidade e acesso de gestor em GET/PUT /api/clientes/{id} em transação única")
    void deveValidarTitularidadeEAcessoDeGestorEmTransacaoUnica() throws Exception {
        UsuarioModel userA = usuarioRepository.save(UsuarioModel.builder()
                .nome("Cliente A").email("clientea@barber.com").senha("hash").role(Role.ROLE_CLIENTE).ativo(true).build());
        UsuarioModel userB = usuarioRepository.save(UsuarioModel.builder()
                .nome("Cliente B").email("clienteb@barber.com").senha("hash").role(Role.ROLE_CLIENTE).ativo(true).build());
        UsuarioModel gestor = usuarioRepository.save(UsuarioModel.builder()
                .nome("Gestor").email("gestor.cli@barber.com").senha("hash").role(Role.ROLE_GESTOR).ativo(true).build());

        ClienteModel clienteA = clienteRepository.save(ClienteModel.builder()
                .nome("Cliente A").email("clientea@barber.com").telefone("11911111111").ativo(true).build());
        ClienteModel clienteB = clienteRepository.save(ClienteModel.builder()
                .nome("Cliente B").email("clienteb@barber.com").telefone("11922222222").ativo(true).build());

        String tokenA = tokenService.gerarToken(userA);
        String tokenGestor = tokenService.gerarToken(gestor);

        // Cliente A lê e atualiza os próprios dados
        mockMvc.perform(get("/api/clientes/" + clienteA.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("clientea@barber.com"));

        mockMvc.perform(put("/api/clientes/" + clienteA.getId())
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Cliente A Atualizado","telefone":"11933333333","email":"clientea@barber.com"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Cliente A Atualizado"));

        // Cliente A NÃO pode ler nem atualizar os dados de Cliente B (IDOR/BOLA)
        mockMvc.perform(get("/api/clientes/" + clienteB.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/clientes/" + clienteB.getId())
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Hack","telefone":"11900000000","email":"clienteb@barber.com"}
                                """))
                .andExpect(status().isForbidden());

        // Gestor pode ler e atualizar qualquer cliente
        mockMvc.perform(put("/api/clientes/" + clienteB.getId())
                        .header("Authorization", "Bearer " + tokenGestor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Cliente B Editado","telefone":"11944444444","email":"clienteb@barber.com"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Cliente B Editado"));

        // ID inexistente deve retornar 404
        mockMvc.perform(get("/api/clientes/999999")
                        .header("Authorization", "Bearer " + tokenGestor))
                .andExpect(status().isNotFound());
    }
}
