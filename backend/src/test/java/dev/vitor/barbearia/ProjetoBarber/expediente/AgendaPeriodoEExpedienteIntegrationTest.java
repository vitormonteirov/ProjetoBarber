package dev.vitor.barbearia.ProjetoBarber.expediente;

import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoModel;
import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoRepository;
import dev.vitor.barbearia.ProjetoBarber.agendamento.StatusAgendamento;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroModel;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroRepository;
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
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class AgendaPeriodoEExpedienteIntegrationTest {

    @Autowired private WebApplicationContext wac;
    @Autowired private AtendimentoHistoricoRepository historicoRepository;
    @Autowired private AgendamentoRepository agendamentoRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private BarbeiroRepository barbeiroRepository;
    @Autowired private ServicoRepository servicoRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private FeriadoRepository feriadoRepository;
    @Autowired private ExpedienteDiaRepository expedienteDiaRepository;
    @Autowired private TokenService tokenService;
    @Autowired private RateLimitingFilter rateLimitingFilter;

    private MockMvc mockMvc;
    private BarbeiroModel barbeiro;
    private ServicoModel servico;
    private UsuarioModel userBarbeiro;
    private UsuarioModel userGestor;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(wac).apply(springSecurity()).build();
        rateLimitingFilter.resetBuckets();
        historicoRepository.deleteAll();
        agendamentoRepository.deleteAll();
        clienteRepository.deleteAll();
        expedienteDiaRepository.deleteAll();
        feriadoRepository.deleteAll();
        barbeiroRepository.deleteAll();
        servicoRepository.deleteAll();
        usuarioRepository.deleteAll();

        barbeiro = barbeiroRepository.save(BarbeiroModel.builder()
                .nome("Barbeiro Agenda")
                .email("barbeiro.agenda@barber.com")
                .telefone("11988881111")
                .ativo(true)
                .horarioInicioExpediente(LocalTime.of(8, 0))
                .horarioFimExpediente(LocalTime.of(19, 0))
                .horarioInicioPausa(LocalTime.of(12, 0))
                .horarioFimPausa(LocalTime.of(13, 0))
                .build());

        servico = servicoRepository.save(ServicoModel.builder()
                .nome("Corte")
                .descricao("Corte simples")
                .preco(new BigDecimal("40.00"))
                .duracaoMinutos(30)
                .ativo(true)
                .build());

        userBarbeiro = usuarioRepository.save(UsuarioModel.builder()
                .nome("Barbeiro Agenda").email("barbeiro.agenda@barber.com").senha("hash")
                .role(Role.ROLE_BARBEIRO).ativo(true).build());
        userGestor = usuarioRepository.save(UsuarioModel.builder()
                .nome("Gestor").email("gestor.expediente@barber.com").senha("hash")
                .role(Role.ROLE_GESTOR).ativo(true).build());
    }

    private String bearer(UsuarioModel usuario) {
        return "Bearer " + tokenService.gerarToken(usuario);
    }

    private AgendamentoModel novoAgendamento(LocalDateTime inicio, StatusAgendamento status) {
        return AgendamentoModel.builder()
                .barbeiro(barbeiro)
                .servico(servico)
                .dataHora(inicio)
                .dataHoraFim(inicio.plusMinutes(30))
                .duracaoTotalMinutos(30)
                .preco(new BigDecimal("40.00"))
                .status(status)
                .nomeNaoUsuario("Cliente Avulso")
                .build();
    }

    /** Próxima data (a partir de depois de amanhã) que cai no dia da semana informado. */
    private static LocalDate proximo(DayOfWeek dia) {
        return LocalDate.now().plusDays(2).with(TemporalAdjusters.nextOrSame(dia));
    }

    // ---------------------------------------------------------------------------------------------
    // Bug: agenda do barbeiro "sumia" com mais de 50 agendamentos no histórico
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Minha agenda deve trazer os agendamentos futuros mesmo com histórico antigo maior que a página")
    void minhaAgendaNaoSomeComHistoricoGrande() throws Exception {
        List<AgendamentoModel> historicoAntigo = new ArrayList<>();
        LocalDateTime base = LocalDate.now().minusDays(40).atTime(9, 0);
        for (int i = 0; i < 60; i++) {
            historicoAntigo.add(novoAgendamento(base.plusMinutes(30L * i), StatusAgendamento.CONCLUIDO));
        }
        agendamentoRepository.saveAll(historicoAntigo);
        AgendamentoModel amanha = agendamentoRepository.save(
                novoAgendamento(LocalDate.now().plusDays(1).atTime(10, 0), StatusAgendamento.AGENDADO));

        // Filtro explícito usado pelo painel (período + status), página de 50
        mockMvc.perform(get("/api/barbeiro/minha-agenda")
                        .header("Authorization", bearer(userBarbeiro))
                        .param("de", LocalDate.now().minusDays(7).toString())
                        .param("ate", LocalDate.now().plusDays(60).toString())
                        .param("status", "AGENDADO")
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id", is(amanha.getId().intValue())));

        // Sem parâmetros (versões antigas do app): janela padrão também exclui o histórico antigo
        mockMvc.perform(get("/api/barbeiro/minha-agenda")
                        .header("Authorization", bearer(userBarbeiro))
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id", is(amanha.getId().intValue())));
    }

    @Test
    @DisplayName("Agenda geral do Gestor filtra por período e rejeita período invertido ou longo demais")
    void agendaGestorFiltraPorPeriodo() throws Exception {
        agendamentoRepository.save(novoAgendamento(LocalDate.now().minusDays(30).atTime(9, 0), StatusAgendamento.AGENDADO));
        AgendamentoModel amanha = agendamentoRepository.save(
                novoAgendamento(LocalDate.now().plusDays(1).atTime(10, 0), StatusAgendamento.AGENDADO));

        mockMvc.perform(get("/api/agendamentos")
                        .header("Authorization", bearer(userGestor))
                        .param("status", "AGENDADO")
                        .param("de", LocalDate.now().toString())
                        .param("ate", LocalDate.now().plusDays(7).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id", is(amanha.getId().intValue())));

        mockMvc.perform(get("/api/agendamentos")
                        .header("Authorization", bearer(userGestor))
                        .param("de", LocalDate.now().plusDays(5).toString())
                        .param("ate", LocalDate.now().toString()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/agendamentos")
                        .header("Authorization", bearer(userGestor))
                        .param("de", LocalDate.now().toString())
                        .param("ate", LocalDate.now().plusDays(365).toString()))
                .andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------------------------------------
    // Expediente semanal
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Folga semanal: domingo sem horários e agendamento no domingo rejeitado")
    void folgaSemanalBloqueiaDisponibilidadeEAgendamento() throws Exception {
        mockMvc.perform(put("/api/gestor/barbeiros/" + barbeiro.getId() + "/expediente-semanal")
                        .header("Authorization", bearer(userGestor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"dias": [
                                  {"diaSemana": 7, "trabalha": false},
                                  {"diaSemana": 6, "trabalha": true, "horarioInicio": "09:00", "horarioFim": "12:00"}
                                ]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath("$[6].diaSemana", is(7)))
                .andExpect(jsonPath("$[6].trabalha", is(false)))
                .andExpect(jsonPath("$[6].personalizado", is(true)))
                .andExpect(jsonPath("$[0].personalizado", is(false)));

        LocalDate domingo = proximo(DayOfWeek.SUNDAY);
        mockMvc.perform(get("/api/agendamentos/disponibilidade")
                        .param("barbeiroId", barbeiro.getId().toString())
                        .param("servicoId", servico.getId().toString())
                        .param("data", domingo.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", bearer(userGestor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"barbeiroId": %d, "servicoId": %d, "dataHora": "%sT10:00:00", "nomeNaoUsuario": "Avulso"}
                                """.formatted(barbeiro.getId(), servico.getId(), domingo)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("não atende neste dia da semana")));

        // Sábado com horário personalizado 09:00–12:00, sem pausa: 6 horários de 30 min
        LocalDate sabado = proximo(DayOfWeek.SATURDAY);
        mockMvc.perform(get("/api/agendamentos/disponibilidade")
                        .param("barbeiroId", barbeiro.getId().toString())
                        .param("servicoId", servico.getId().toString())
                        .param("data", sabado.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)))
                .andExpect(jsonPath("$[0]", is("09:00:00")))
                .andExpect(jsonPath("$[5]", is("11:30:00")));

        // Dia sem personalização continua com o horário padrão (08:00–19:00 com pausa 12–13 = 20 horários)
        LocalDate quarta = proximo(DayOfWeek.WEDNESDAY);
        mockMvc.perform(get("/api/agendamentos/disponibilidade")
                        .param("barbeiroId", barbeiro.getId().toString())
                        .param("servicoId", servico.getId().toString())
                        .param("data", quarta.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(20)));
    }

    @Test
    @DisplayName("Domingo é fechado por padrão: sem horários, agendamento rejeitado e grade mostra folga")
    void domingoFechadoPorPadrao() throws Exception {
        LocalDate domingo = proximo(DayOfWeek.SUNDAY);
        mockMvc.perform(get("/api/agendamentos/disponibilidade")
                        .param("barbeiroId", barbeiro.getId().toString())
                        .param("servicoId", servico.getId().toString())
                        .param("data", domingo.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", bearer(userGestor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"barbeiroId": %d, "servicoId": %d, "dataHora": "%sT10:00:00", "nomeNaoUsuario": "Avulso"}
                                """.formatted(barbeiro.getId(), servico.getId(), domingo)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("não abre aos domingos")));

        mockMvc.perform(get("/api/gestor/barbeiros/" + barbeiro.getId() + "/expediente-semanal")
                        .header("Authorization", bearer(userGestor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[6].diaSemana", is(7)))
                .andExpect(jsonPath("$[6].trabalha", is(false)))
                .andExpect(jsonPath("$[6].personalizado", is(false)))
                .andExpect(jsonPath("$[5].trabalha", is(true)));
    }

    @Test
    @DisplayName("Gestor pode abrir o domingo para um barbeiro específico na grade semanal")
    void gestorPodeAbrirDomingoParaUmBarbeiro() throws Exception {
        mockMvc.perform(put("/api/gestor/barbeiros/" + barbeiro.getId() + "/expediente-semanal")
                        .header("Authorization", bearer(userGestor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"dias": [{"diaSemana": 7, "trabalha": true, "horarioInicio": "09:00", "horarioFim": "12:00"}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[6].trabalha", is(true)))
                .andExpect(jsonPath("$[6].personalizado", is(true)));

        LocalDate domingo = proximo(DayOfWeek.SUNDAY);
        mockMvc.perform(get("/api/agendamentos/disponibilidade")
                        .param("barbeiroId", barbeiro.getId().toString())
                        .param("servicoId", servico.getId().toString())
                        .param("data", domingo.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)));
    }

    @Test
    @DisplayName("Grade semanal inválida é rejeitada e só o Gestor pode alterá-la")
    void gradeSemanalValidaERestritaAoGestor() throws Exception {
        String fimAntesDoInicio = """
                {"dias": [{"diaSemana": 1, "trabalha": true, "horarioInicio": "18:00", "horarioFim": "09:00"}]}
                """;
        mockMvc.perform(put("/api/gestor/barbeiros/" + barbeiro.getId() + "/expediente-semanal")
                        .header("Authorization", bearer(userGestor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(fimAntesDoInicio))
                .andExpect(status().isBadRequest());

        String pausaForaDoExpediente = """
                {"dias": [{"diaSemana": 1, "trabalha": true, "horarioInicio": "09:00", "horarioFim": "18:00",
                           "pausaInicio": "18:30", "pausaFim": "19:00"}]}
                """;
        mockMvc.perform(put("/api/gestor/barbeiros/" + barbeiro.getId() + "/expediente-semanal")
                        .header("Authorization", bearer(userGestor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pausaForaDoExpediente))
                .andExpect(status().isBadRequest());

        String diaRepetido = """
                {"dias": [{"diaSemana": 2, "trabalha": false}, {"diaSemana": 2, "trabalha": false}]}
                """;
        mockMvc.perform(put("/api/gestor/barbeiros/" + barbeiro.getId() + "/expediente-semanal")
                        .header("Authorization", bearer(userGestor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(diaRepetido))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/gestor/barbeiros/" + barbeiro.getId() + "/expediente-semanal")
                        .header("Authorization", bearer(userBarbeiro))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dias\": []}"))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------------------------------------
    // Feriados
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Feriado fecha a barbearia: sem horários, agendamento rejeitado e aviso de agendamentos já marcados")
    void feriadoFechaBarbearia() throws Exception {
        LocalDate quinta = proximo(DayOfWeek.THURSDAY);
        agendamentoRepository.save(novoAgendamento(quinta.atTime(15, 0), StatusAgendamento.AGENDADO));

        String resposta = mockMvc.perform(post("/api/gestor/feriados")
                        .header("Authorization", bearer(userGestor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"data\": \"%s\", \"descricao\": \"Feriado de teste\"}".formatted(quinta)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.agendamentosAtivosNoDia", is(1)))
                .andReturn().getResponse().getContentAsString();

        mockMvc.perform(post("/api/gestor/feriados")
                        .header("Authorization", bearer(userGestor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"data\": \"%s\", \"descricao\": \"Duplicado\"}".formatted(quinta)))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/agendamentos/disponibilidade")
                        .param("barbeiroId", barbeiro.getId().toString())
                        .param("servicoId", servico.getId().toString())
                        .param("data", quinta.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", bearer(userGestor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"barbeiroId": %d, "servicoId": %d, "dataHora": "%sT10:00:00", "nomeNaoUsuario": "Avulso"}
                                """.formatted(barbeiro.getId(), servico.getId(), quinta)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("Feriado de teste")));

        mockMvc.perform(get("/api/gestor/feriados").header("Authorization", bearer(userGestor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        Long feriadoId = feriadoRepository.findByData(quinta).orElseThrow().getId();
        mockMvc.perform(delete("/api/gestor/feriados/" + feriadoId).header("Authorization", bearer(userGestor)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/agendamentos/disponibilidade")
                        .param("barbeiroId", barbeiro.getId().toString())
                        .param("servicoId", servico.getId().toString())
                        .param("data", quinta.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(19)));

        // Barbeiro não gerencia feriados
        mockMvc.perform(get("/api/gestor/feriados").header("Authorization", bearer(userBarbeiro)))
                .andExpect(status().isForbidden());
        org.junit.jupiter.api.Assertions.assertTrue(resposta.contains("Feriado de teste"));
    }
}
