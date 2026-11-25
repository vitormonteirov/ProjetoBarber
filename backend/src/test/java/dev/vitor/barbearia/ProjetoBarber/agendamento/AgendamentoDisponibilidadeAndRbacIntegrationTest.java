package dev.vitor.barbearia.ProjetoBarber.agendamento;

import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroModel;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroRepository;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteModel;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteRepository;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoRepository;
import dev.vitor.barbearia.ProjetoBarber.security.RateLimitingFilter;
import dev.vitor.barbearia.ProjetoBarber.security.TokenService;
import dev.vitor.barbearia.ProjetoBarber.servico.ServicoModel;
import dev.vitor.barbearia.ProjetoBarber.servico.ServicoRepository;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class AgendamentoDisponibilidadeAndRbacIntegrationTest {

    @Autowired
    private WebApplicationContext wac;

    @Autowired
    private AtendimentoHistoricoRepository historicoRepository;

    @Autowired
    private AgendamentoRepository agendamentoRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private BarbeiroRepository barbeiroRepository;

    @Autowired
    private ServicoRepository servicoRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private RateLimitingFilter rateLimitingFilter;

    private MockMvc mockMvc;
    private BarbeiroModel barbeiroAtivo;
    private BarbeiroModel barbeiroInativo;
    private ServicoModel servico;
    private UsuarioModel userCliente;
    private UsuarioModel userBarbeiro;
    private UsuarioModel userGestor;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(wac)
                .apply(springSecurity())
                .build();
        rateLimitingFilter.resetBuckets();
        historicoRepository.deleteAll();
        agendamentoRepository.deleteAll();
        clienteRepository.deleteAll();
        barbeiroRepository.deleteAll();
        servicoRepository.deleteAll();
        usuarioRepository.deleteAll();

        barbeiroAtivo = barbeiroRepository.save(BarbeiroModel.builder()
                .nome("Barbeiro Ativo")
                .email("barbeiro.ativo@barber.com")
                .telefone("11988881111")
                .ativo(true)
                .horarioInicioExpediente(LocalTime.of(9, 0))
                .horarioFimExpediente(LocalTime.of(23, 30))
                .horarioInicioPausa(LocalTime.of(12, 0))
                .horarioFimPausa(LocalTime.of(13, 0))
                .build());

        barbeiroInativo = barbeiroRepository.save(BarbeiroModel.builder()
                .nome("Barbeiro Inativo")
                .email("barbeiro.inativo@barber.com")
                .telefone("11988882222")
                .ativo(false)
                .build());

        servico = servicoRepository.save(ServicoModel.builder()
                .nome("Corte Completo")
                .descricao("Corte + finalização")
                .preco(new BigDecimal("50.00"))
                .duracaoMinutos(120)
                .ativo(true)
                .build());

        userCliente = usuarioRepository.save(UsuarioModel.builder()
                .nome("Cliente Comum")
                .email("cliente.comum@barber.com")
                .senha("hash")
                .role(Role.ROLE_CLIENTE)
                .ativo(true)
                .build());
        clienteRepository.save(ClienteModel.builder()
                .nome("Cliente Comum")
                .email("cliente.comum@barber.com")
                .telefone("11977771111")
                .ativo(true)
                .build());

        userBarbeiro = usuarioRepository.save(UsuarioModel.builder()
                .nome("Barbeiro Ativo")
                .email("barbeiro.ativo@barber.com")
                .senha("hash")
                .role(Role.ROLE_BARBEIRO)
                .ativo(true)
                .build());

        userGestor = usuarioRepository.save(UsuarioModel.builder()
                .nome("Gestor")
                .email("gestor.ag@barber.com")
                .senha("hash")
                .role(Role.ROLE_GESTOR)
                .ativo(true)
                .build());
    }

    @Test
    @DisplayName("GET /api/agendamentos/disponibilidade não deve travar com servicoIds duplicados e deve rejeitar barbeiro inativo/inexistente")
    void disponibilidadeDeveProtegerContraWrapAroundEBarbeiroInativo() throws Exception {
        LocalDate data = LocalDate.now().plusDays(2);
        String repeatedIds = (servico.getId() + ",").repeat(12);
        repeatedIds = repeatedIds.substring(0, repeatedIds.length() - 1);

        mockMvc.perform(get("/api/agendamentos/disponibilidade")
                        .param("barbeiroId", barbeiroAtivo.getId().toString())
                        .param("servicoIds", repeatedIds)
                        .param("data", data.toString()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/agendamentos/disponibilidade")
                        .param("barbeiroId", barbeiroInativo.getId().toString())
                        .param("servicoId", servico.getId().toString())
                        .param("data", data.toString()))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/agendamentos/disponibilidade")
                        .param("barbeiroId", "999999")
                        .param("servicoId", servico.getId().toString())
                        .param("data", data.toString()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("POST /api/agendamentos deve exigir login para usuário comum e permitir agendamento sem conta apenas para BARBEIRO ou GESTOR")
    void postAgendamentosDeveRestringirAgendamentoSemLoginABarbeiroEGestor() throws Exception {
        LocalDate data = LocalDate.now().plusDays(2);
        if (data.getDayOfWeek() == java.time.DayOfWeek.SUNDAY) {
            data = data.plusDays(1); // a barbearia não abre aos domingos
        }

        String payloadAvulso = """
                {
                  "barbeiroId": %d,
                  "servicoId": %d,
                  "dataHora": "%sT14:00:00",
                  "nomeNaoUsuario": "Cliente Balcão",
                  "telefoneNaoUsuario": "11999998888"
                }
                """.formatted(barbeiroAtivo.getId(), servico.getId(), data);

        // Anônimo sem login -> bloqueado (4xx)
        mockMvc.perform(post("/api/agendamentos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadAvulso))
                .andExpect(status().is4xxClientError());

        // Usuário comum (ROLE_CLIENTE) tentando informar nomeNaoUsuario -> 403 Forbidden
        mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", "Bearer " + tokenService.gerarToken(userCliente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadAvulso))
                .andExpect(status().isForbidden());

        // Usuário comum (ROLE_CLIENTE) logado agendando para a própria conta -> 201 Created
        String payloadClienteLogado = """
                {
                  "barbeiroId": %d,
                  "servicoId": %d,
                  "dataHora": "%sT09:00:00"
                }
                """.formatted(barbeiroAtivo.getId(), servico.getId(), data);

        mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", "Bearer " + tokenService.gerarToken(userCliente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadClienteLogado))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isNaoUsuario").value(false));

        // ROLE_BARBEIRO agendando para cliente sem login (nomeNaoUsuario) -> 201 Created
        mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", "Bearer " + tokenService.gerarToken(userBarbeiro))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadAvulso))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isNaoUsuario").value(true))
                .andExpect(jsonPath("$.nomeNaoUsuario").value("Cliente Balcão"));

        // ROLE_GESTOR agendando para cliente sem login (nomeNaoUsuario) -> 201 Created
        String payloadGestorAvulso = """
                {
                  "barbeiroId": %d,
                  "servicoId": %d,
                  "dataHora": "%sT17:00:00",
                  "nomeNaoUsuario": "Cliente Telefone"
                }
                """.formatted(barbeiroAtivo.getId(), servico.getId(), data);

        mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", "Bearer " + tokenService.gerarToken(userGestor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadGestorAvulso))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isNaoUsuario").value(true))
                .andExpect(jsonPath("$.nomeNaoUsuario").value("Cliente Telefone"));
    }
}
