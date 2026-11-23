package dev.vitor.barbearia.ProjetoBarber.agendamento;

import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroModel;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroRepository;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteModel;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteRepository;
import dev.vitor.barbearia.ProjetoBarber.fidelidade.FidelidadePolicy;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoModel;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoRepository;
import dev.vitor.barbearia.ProjetoBarber.historico.FormaPagamento;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class ClienteFidelidadeControllerIntegrationTest {

    @Autowired
    private WebApplicationContext wac;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private BarbeiroRepository barbeiroRepository;

    @Autowired
    private ServicoRepository servicoRepository;

    @Autowired
    private AgendamentoRepository agendamentoRepository;

    @Autowired
    private AtendimentoHistoricoRepository historicoRepository;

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
        barbeiroRepository.deleteAll();
        servicoRepository.deleteAll();
        usuarioRepository.deleteAll();
    }

    @Test
    @DisplayName("GET /api/clientes/me/fidelidade deve exigir autenticação e retornar resumo consolidado do cliente")
    void deveRetornarResumoDeFidelidadeParaClienteAutenticado() throws Exception {
        // Sem autenticação deve ser bloqueado
        mockMvc.perform(get("/api/clientes/me/fidelidade"))
                .andExpect(status().is4xxClientError());

        String email = "fidelidade.cliente@barber.com";
        UsuarioModel usuario = usuarioRepository.save(UsuarioModel.builder()
                .nome("Cliente Fiel")
                .email(email)
                .senha("hash")
                .role(Role.ROLE_CLIENTE)
                .ativo(true)
                .build());

        ClienteModel cliente = clienteRepository.save(ClienteModel.builder()
                .nome("Cliente Fiel")
                .email(email)
                .telefone("11999990001")
                .ativo(true)
                .build());

        BarbeiroModel barbeiro = barbeiroRepository.save(BarbeiroModel.builder()
                .nome("Barbeiro Fiel")
                .email("barbeiro.fidelidade@barber.com")
                .telefone("11988880001")
                .ativo(true)
                .build());

        ServicoModel servico = servicoRepository.save(ServicoModel.builder()
                .nome("Corte")
                .descricao("Corte social")
                .preco(new BigDecimal("45.00"))
                .duracaoMinutos(30)
                .ativo(true)
                .build());

        // 9 atendimentos concluídos no histórico + 1 falta (NAO_COMPARECEU)
        for (int i = 1; i <= 9; i++) {
            LocalDateTime dt = LocalDateTime.now().minusDays(20 - i);
            historicoRepository.save(AtendimentoHistoricoModel.builder()
                    .agendamentoId(1000L + i)
                    .barbeiroId(barbeiro.getId())
                    .barbeiroNome(barbeiro.getNome())
                    .servicoId(servico.getId())
                    .servicoNome(servico.getNome())
                    .clienteId(cliente.getId())
                    .clienteNome(cliente.getNome())
                    .clienteNaoUsuario(false)
                    .dataHoraAtendimento(dt)
                    .dataHoraConclusao(dt.plusMinutes(30))
                    .valorTabela(new BigDecimal("45.00"))
                    .valorPago(new BigDecimal("45.00"))
                    .formaPagamento(FormaPagamento.PIX)
                    .percentualComissao(new BigDecimal("50.00"))
                    .valorComissao(new BigDecimal("22.50"))
                    .concluidoPor(barbeiro.getEmail())
                    .build());
        }

        agendamentoRepository.save(AgendamentoModel.builder()
                .cliente(cliente)
                .barbeiro(barbeiro)
                .servico(servico)
                .dataHora(LocalDateTime.now().minusDays(1))
                .dataHoraFim(LocalDateTime.now().minusDays(1).plusMinutes(30))
                .preco(new BigDecimal("45.00"))
                .duracaoTotalMinutos(30)
                .status(StatusAgendamento.NAO_COMPARECEU)
                .build());

        mockMvc.perform(get("/api/clientes/me/fidelidade")
                        .header("Authorization", "Bearer " + tokenService.gerarToken(usuario)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clienteId").value(cliente.getId()))
                .andExpect(jsonPath("$.clienteNome").value("Cliente Fiel"))
                .andExpect(jsonPath("$.totalAtendimentosConcluidos").value(9))
                .andExpect(jsonPath("$.metaSelos").value(FidelidadePolicy.META_SELOS_FIDELIDADE))
                .andExpect(jsonPath("$.selosNoCicloAtual").value(9))
                .andExpect(jsonPath("$.faltamParaRecompensa").value(1))
                .andExpect(jsonPath("$.recompensasAcumuladas").value(0))
                .andExpect(jsonPath("$.proximaVisitaComRecompensa").value(true))
                .andExpect(jsonPath("$.totalFaltasNoShow").value(1));
    }
}
