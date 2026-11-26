package dev.vitor.barbearia.ProjetoBarber.agendamento;

import dev.vitor.barbearia.ProjetoBarber.config.TimeConfig;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroModel;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroRepository;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BloqueioAgendaRepository;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteModel;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteRepository;
import dev.vitor.barbearia.ProjetoBarber.expediente.ExpedienteDiaRepository;
import dev.vitor.barbearia.ProjetoBarber.expediente.FeriadoRepository;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoModel;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoRepository;
import dev.vitor.barbearia.ProjetoBarber.historico.FormaPagamento;
import dev.vitor.barbearia.ProjetoBarber.servico.ServicoModel;
import dev.vitor.barbearia.ProjetoBarber.servico.ServicoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Concorrência REAL contra PostgreSQL 16 (Testcontainers): várias threads disputando o mesmo recurso ao
 * mesmo tempo. Mocks não pegam falhas de lock pessimista/otimista; aqui os locks FOR UPDATE do banco
 * são de fato exercitados.
 */
@SpringBootTest
class ConcorrenciaAgendaIntegrationTest {

    private static final int THREADS = 6;

    @Autowired private AgendamentoService agendamentoService;
    @Autowired private AgendamentoRepository agendamentoRepository;
    @Autowired private AtendimentoHistoricoRepository historicoRepository;
    @Autowired private BarbeiroRepository barbeiroRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private ServicoRepository servicoRepository;
    @Autowired private BloqueioAgendaRepository bloqueioAgendaRepository;
    @Autowired private ExpedienteDiaRepository expedienteDiaRepository;
    @Autowired private FeriadoRepository feriadoRepository;

    private BarbeiroModel barbeiroA;
    private BarbeiroModel barbeiroB;
    private ServicoModel servico;

    @BeforeEach
    void setUp() {
        historicoRepository.deleteAll();
        agendamentoRepository.deleteAll();
        bloqueioAgendaRepository.deleteAll();
        expedienteDiaRepository.deleteAll();
        feriadoRepository.deleteAll();
        clienteRepository.deleteAll();
        barbeiroRepository.deleteAll();
        servicoRepository.deleteAll();

        barbeiroA = barbeiroRepository.save(novoBarbeiro("Barbeiro A", "conc.a@barber.com", "11900000001"));
        barbeiroB = barbeiroRepository.save(novoBarbeiro("Barbeiro B", "conc.b@barber.com", "11900000002"));
        servico = servicoRepository.save(ServicoModel.builder()
                .nome("Corte Concorrência")
                .descricao("Teste")
                .preco(new BigDecimal("50.00"))
                .duracaoMinutos(30)
                .ativo(true)
                .build());
    }

    @Test
    @DisplayName("Double-booking: N threads no mesmo horário do mesmo barbeiro -> exatamente 1 agendamento")
    void doubleBookingSimultaneoGeraApenasUmAgendamento() throws Exception {
        // Próxima quarta-feira (dia útil aberto por padrão) a pelo menos 2 dias, às 15:00, na grade de 30 min.
        LocalDate hoje = LocalDate.now(TimeConfig.ZONE_BRASILIA);
        LocalDate quarta = hoje.plusDays(2).with(TemporalAdjusters.nextOrSame(DayOfWeek.WEDNESDAY));
        LocalDateTime slot = quarta.atTime(15, 0);

        List<Callable<Boolean>> tarefas = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            final int n = i;
            tarefas.add(() -> {
                agendamentoService.agendar(
                        new AgendamentoDTO(null, barbeiroA.getId(), servico.getId(), slot,
                                "Cliente Balcão " + n, "1199999000" + n),
                        null, true, null);
                return true;
            });
        }

        int sucessos = executarSimultaneamente(tarefas);

        assertEquals(1, sucessos, "Somente uma das reservas simultâneas pode ser aceita");
        long noSlot = agendamentoRepository.findAll().stream()
                .filter(a -> a.getStatus() == StatusAgendamento.AGENDADO && slot.equals(a.getDataHora()))
                .count();
        assertEquals(1, noSlot, "O banco deve conter exatamente 1 agendamento AGENDADO no horário disputado");
    }

    @Test
    @DisplayName("Fidelidade: duas conclusões simultâneas na 10ª visita concedem o prêmio uma única vez")
    void conclusoesSimultaneasConcedemDescontoUmaVez() throws Exception {
        ClienteModel cliente = clienteRepository.save(ClienteModel.builder()
                .nome("Cliente Fiel")
                .email("cliente.fiel.conc@barber.com")
                .telefone("11955554444")
                .ativo(true)
                .build());

        // 9 atendimentos já concluídos: a próxima conclusão é a 10ª visita (elegível ao prêmio).
        LocalDateTime base = LocalDateTime.now(TimeConfig.ZONE_BRASILIA).minusDays(60);
        for (int i = 0; i < 9; i++) {
            historicoRepository.save(AtendimentoHistoricoModel.builder()
                    .agendamentoId(900_000L + i)
                    .barbeiroId(barbeiroA.getId())
                    .barbeiroNome(barbeiroA.getNome())
                    .servicoId(servico.getId())
                    .servicoNome(servico.getNome())
                    .clienteId(cliente.getId())
                    .clienteNome(cliente.getNome())
                    .clienteNaoUsuario(false)
                    .dataHoraAtendimento(base.plusDays(i))
                    .dataHoraConclusao(base.plusDays(i).plusMinutes(30))
                    .valorTabela(new BigDecimal("50.00"))
                    .valorPago(new BigDecimal("50.00"))
                    .formaPagamento(FormaPagamento.PIX)
                    .percentualComissao(new BigDecimal("50.00"))
                    .valorComissao(new BigDecimal("25.00"))
                    .descontoFidelidadeAplicado(false)
                    .concluidoPor("seed@barber.com")
                    .build());
        }

        // Dois atendimentos do mesmo cliente com barbeiros diferentes, já iniciados (passado).
        LocalDateTime inicio = LocalDateTime.now(TimeConfig.ZONE_BRASILIA).minusHours(2)
                .withSecond(0).withNano(0);
        AgendamentoModel corte = agendamentoRepository.save(agendamentoPassado(cliente, barbeiroA, inicio));
        AgendamentoModel barba = agendamentoRepository.save(agendamentoPassado(cliente, barbeiroB, inicio));

        List<Callable<Boolean>> tarefas = List.of(
                () -> {
                    agendamentoService.concluirAtendimento(corte.getId(), "gestor@barber.com", true,
                            new ConcluirAtendimentoDTO(null, FormaPagamento.PIX));
                    return true;
                },
                () -> {
                    agendamentoService.concluirAtendimento(barba.getId(), "gestor@barber.com", true,
                            new ConcluirAtendimentoDTO(null, FormaPagamento.DINHEIRO));
                    return true;
                });

        int sucessos = executarSimultaneamente(tarefas);

        assertEquals(2, sucessos, "Ambas as conclusões devem ser registradas (apenas serializadas pelo lock)");
        long premiados = historicoRepository.findAll().stream()
                .filter(h -> cliente.getId().equals(h.getClienteId()))
                .filter(h -> Boolean.TRUE.equals(h.getDescontoFidelidadeAplicado()))
                .count();
        assertEquals(1, premiados, "O prêmio da 10ª visita não pode ser concedido duas vezes no mesmo ciclo");
    }

    // ---------------------------------------------------------------------------------------------

    /** Libera todas as tarefas ao mesmo tempo e retorna quantas terminaram sem exceção. */
    private static int executarSimultaneamente(List<Callable<Boolean>> tarefas) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tarefas.size());
        CountDownLatch largada = new CountDownLatch(1);
        try {
            List<Future<Boolean>> futuros = new ArrayList<>();
            for (Callable<Boolean> tarefa : tarefas) {
                futuros.add(pool.submit(() -> {
                    largada.await();
                    try {
                        return tarefa.call();
                    } catch (Exception e) {
                        return false; // conflito esperado (409 / lock / versão)
                    }
                }));
            }
            largada.countDown();
            int sucessos = 0;
            for (Future<Boolean> f : futuros) {
                if (Boolean.TRUE.equals(f.get(60, TimeUnit.SECONDS))) {
                    sucessos++;
                }
            }
            return sucessos;
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));
        }
    }

    private static BarbeiroModel novoBarbeiro(String nome, String email, String telefone) {
        return BarbeiroModel.builder()
                .nome(nome)
                .email(email)
                .telefone(telefone)
                .ativo(true)
                .horarioInicioExpediente(LocalTime.of(9, 0))
                .horarioFimExpediente(LocalTime.of(19, 0))
                .horarioInicioPausa(LocalTime.of(12, 0))
                .horarioFimPausa(LocalTime.of(13, 0))
                .build();
    }

    private AgendamentoModel agendamentoPassado(ClienteModel cliente, BarbeiroModel barbeiro, LocalDateTime inicio) {
        return AgendamentoModel.builder()
                .cliente(cliente)
                .barbeiro(barbeiro)
                .servico(servico)
                .dataHora(inicio)
                .dataHoraFim(inicio.plusMinutes(30))
                .preco(new BigDecimal("50.00"))
                .duracaoTotalMinutos(30)
                .status(StatusAgendamento.AGENDADO)
                .build();
    }
}
