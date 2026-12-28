package dev.vitor.barbearia.ProjetoBarber.agendamento;

import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroModel;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroService;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteModel;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteService;
import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ConflictException;
import dev.vitor.barbearia.ProjetoBarber.expediente.ExpedienteService;
import dev.vitor.barbearia.ProjetoBarber.expediente.JornadaDia;
import dev.vitor.barbearia.ProjetoBarber.fidelidade.FidelidadePolicy;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoModel;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoRepository;
import dev.vitor.barbearia.ProjetoBarber.historico.FormaPagamento;
import dev.vitor.barbearia.ProjetoBarber.servico.ServicoModel;
import dev.vitor.barbearia.ProjetoBarber.servico.ServicoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AgendamentoServiceTest {

    @Mock
    private AgendamentoRepository agendamentoRepository;

    @Mock
    private ClienteService clienteService;

    @Mock
    private BarbeiroService barbeiroService;

    @Mock
    private ServicoService servicoService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private AtendimentoHistoricoRepository historicoRepository;

    @Mock
    private dev.vitor.barbearia.ProjetoBarber.barbeiro.BloqueioAgendaRepository bloqueioAgendaRepository;

    @org.mockito.Spy
    private FidelidadePolicy fidelidadePolicy = new FidelidadePolicy();

    @org.mockito.Spy
    private AgendamentoMapper agendamentoMapper = new AgendamentoMapper(fidelidadePolicy);

    @Mock
    private ExpedienteService expedienteService;

    @InjectMocks
    private AgendamentoService agendamentoService;

    private ClienteModel cliente;
    private BarbeiroModel barbeiro;
    private ServicoModel servico;
    private LocalDateTime horarioFuturo;

    @BeforeEach
    void setUp() {
        // Sem feriado nem grade semanal: a jornada é o horário padrão do cadastro do barbeiro
        lenient().when(expedienteService.jornadaDo(any(), any())).thenAnswer(inv -> {
            BarbeiroModel b = inv.getArgument(0);
            return JornadaDia.aberto(b.getHorarioInicioExpediente(), b.getHorarioFimExpediente(),
                    b.getHorarioInicioPausa(), b.getHorarioFimPausa());
        });
        cliente = ClienteModel.builder().id(1L).nome("João").ativo(true).build();
        barbeiro = BarbeiroModel.builder().id(1L).nome("Carlos").email("carlos@barber.com").ativo(true).build();
        servico = ServicoModel.builder().id(1L).nome("Corte Degrade").duracaoMinutos(40).preco(new BigDecimal("45.00")).ativo(true).build();
        horarioFuturo = LocalDateTime.now().plusDays(1).withHour(14).withMinute(0);
    }

    @Test
    @DisplayName("Deve agendar com sucesso para cliente cadastrado e emitir evento assíncrono")
    void deveAgendarComSucesso() {
        AgendamentoDTO dto = new AgendamentoDTO(1L, 1L, 1L, horarioFuturo);

        when(clienteService.buscarPorId(1L)).thenReturn(Optional.of(cliente));
        when(barbeiroService.buscarPorIdComLock(1L)).thenReturn(Optional.of(barbeiro));
        when(servicoService.buscarPorIds(any())).thenReturn(java.util.List.of(servico));
        when(agendamentoRepository.existsByClienteIdAndBarbeiroIdAndDiaLimit(eq(1L), eq(1L), any(), any(), eq(StatusAgendamento.AGENDADO))).thenReturn(false);
        when(agendamentoRepository.existsConflitoHorarioBarbeiro(eq(1L), eq(horarioFuturo), any(), eq(StatusAgendamento.AGENDADO))).thenReturn(false);
        when(agendamentoRepository.save(any(AgendamentoModel.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AgendamentoModel resultado = agendamentoService.agendar(dto);

        assertNotNull(resultado);
        assertEquals(StatusAgendamento.AGENDADO, resultado.getStatus());
        assertEquals(new BigDecimal("45.00"), resultado.getPreco());
        assertEquals(horarioFuturo.plusMinutes(40), resultado.getDataHoraFim());
        verify(agendamentoRepository, times(1)).save(any(AgendamentoModel.class));
        verify(eventPublisher, times(1)).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("Deve agendar para cliente não cadastrado (não usuário) informando nome e telefone")
    void deveAgendarParaNaoUsuario() {
        AgendamentoDTO dto = new AgendamentoDTO(null, 1L, 1L, horarioFuturo, "Marcos Avulso", "11988887777");

        when(barbeiroService.buscarPorIdComLock(1L)).thenReturn(Optional.of(barbeiro));
        when(servicoService.buscarPorIds(any())).thenReturn(java.util.List.of(servico));
        when(agendamentoRepository.existsConflitoHorarioBarbeiro(eq(1L), eq(horarioFuturo), any(), eq(StatusAgendamento.AGENDADO))).thenReturn(false);
        when(agendamentoRepository.save(any(AgendamentoModel.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AgendamentoModel resultado = agendamentoService.agendar(dto);

        assertNotNull(resultado);
        assertNull(resultado.getCliente());
        assertEquals("Marcos Avulso", resultado.getNomeNaoUsuario());
        assertEquals("11988887777", resultado.getTelefoneNaoUsuario());
        verify(clienteService, never()).buscarPorId(any());
        verify(eventPublisher, times(1)).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("Gestor pode alterar horário de qualquer barbeiro")
    void gestorPodeAlterarHorarioDeQualquerBarbeiro() {
        AgendamentoModel agendamento = AgendamentoModel.builder()
                .id(5L)
                .barbeiro(barbeiro)
                .dataHora(horarioFuturo)
                .dataHoraFim(horarioFuturo.plusMinutes(30))
                .status(StatusAgendamento.AGENDADO)
                .build();

        LocalDateTime novoHorario = horarioFuturo.plusHours(2);
        AlterarHorarioDTO dto = new AlterarHorarioDTO(novoHorario, "Cliente solicitou via WhatsApp");

        when(agendamentoRepository.findBarbeiroIdById(5L)).thenReturn(Optional.of(1L));
        when(agendamentoRepository.findByIdWithLock(5L)).thenReturn(Optional.of(agendamento));
        when(barbeiroService.buscarPorIdComLock(1L)).thenReturn(Optional.of(barbeiro));
        when(agendamentoRepository.existsConflitoHorarioBarbeiroIgnorandoId(eq(1L), eq(novoHorario), any(), eq(StatusAgendamento.AGENDADO), eq(5L))).thenReturn(false);
        when(agendamentoRepository.save(any(AgendamentoModel.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AgendamentoModel resultado = agendamentoService.alterarHorarioPeloBarbeiroOuGestor(
                5L, "gestor@tenoriosbarber.com", true, dto);

        assertEquals(novoHorario, resultado.getDataHora());
        assertTrue(resultado.getNotaAlteracao().contains("Alterado pelo Gestor"));

        // Ordem de locks canônica (barbeiro -> agendamento) para não gerar deadlock com agendar()/desativação
        var ordem = inOrder(barbeiroService, agendamentoRepository);
        ordem.verify(barbeiroService).buscarPorIdComLock(1L);
        ordem.verify(agendamentoRepository).findByIdWithLock(5L);
    }

    @Test
    @DisplayName("Deve lançar ConflictException quando houver conflito de horário para o barbeiro")
    void deveLancarExcecaoQuandoConflitoDeHorario() {
        AgendamentoDTO dto = new AgendamentoDTO(1L, 1L, 1L, horarioFuturo);

        when(clienteService.buscarPorId(1L)).thenReturn(Optional.of(cliente));
        when(barbeiroService.buscarPorIdComLock(1L)).thenReturn(Optional.of(barbeiro));
        when(servicoService.buscarPorIds(any())).thenReturn(java.util.List.of(servico));
        when(agendamentoRepository.existsByClienteIdAndBarbeiroIdAndDiaLimit(eq(1L), eq(1L), any(), any(), eq(StatusAgendamento.AGENDADO))).thenReturn(false);
        when(agendamentoRepository.existsConflitoHorarioBarbeiro(eq(1L), eq(horarioFuturo), any(), eq(StatusAgendamento.AGENDADO))).thenReturn(true);

        ConflictException exception = assertThrows(ConflictException.class, () -> agendamentoService.agendar(dto));
        assertTrue(exception.getMessage().contains("acabou de ficar indisponível"));
        // Ordem barbeiro -> cliente: o cliente é travado e revalidado depois do lock do barbeiro
        var ordem = inOrder(barbeiroService, clienteService);
        ordem.verify(barbeiroService).buscarPorIdComLock(1L);
        ordem.verify(clienteService).bloquearEValidarAtivo(1L);
        verify(agendamentoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve impedir cancelamento com menos de 1 hora de antecedência")
    void deveImpedirCancelamentoComPoucaAntecedencia() {
        LocalDateTime emCinquentaMinutos = LocalDateTime.now().plusMinutes(50);
        AgendamentoModel agendamento = AgendamentoModel.builder()
                .id(10L)
                .dataHora(emCinquentaMinutos)
                .status(StatusAgendamento.AGENDADO)
                .build();

        when(agendamentoRepository.findByIdWithLock(10L)).thenReturn(Optional.of(agendamento));

        assertThrows(BusinessRuleException.class, () -> agendamentoService.cancelar(10L));
    }

    @Test
    @DisplayName("Deve concluir atendimento e gravar snapshot imutável no histórico com comissão calculada")
    void deveConcluirAtendimentoEGravarHistorico() {
        barbeiro.setPercentualComissao(new BigDecimal("40.00"));
        AgendamentoModel agendamento = AgendamentoModel.builder()
                .id(20L)
                .cliente(cliente)
                .barbeiro(barbeiro)
                .servico(servico)
                .dataHora(LocalDateTime.now().minusMinutes(30))
                .preco(new BigDecimal("50.00"))
                .status(StatusAgendamento.AGENDADO)
                .build();

        when(agendamentoRepository.findByIdWithLock(20L)).thenReturn(Optional.of(agendamento));
        when(historicoRepository.existsByAgendamentoId(20L)).thenReturn(false);
        when(historicoRepository.save(any(AtendimentoHistoricoModel.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ConcluirAtendimentoDTO dto = new ConcluirAtendimentoDTO(new BigDecimal("60.00"), FormaPagamento.PIX);
        AtendimentoHistoricoModel historico = agendamentoService.concluirAtendimento(
                20L, "carlos@barber.com", false, dto);

        assertEquals(StatusAgendamento.CONCLUIDO, agendamento.getStatus());
        assertEquals("Carlos", historico.getBarbeiroNome());
        assertEquals("Corte Degrade", historico.getServicoNome());
        assertEquals(new BigDecimal("60.00"), historico.getValorPago());
        assertEquals(FormaPagamento.PIX, historico.getFormaPagamento());
        assertEquals(new BigDecimal("40.00"), historico.getPercentualComissao());
        assertEquals(new BigDecimal("24.00"), historico.getValorComissao());
    }

    @Test
    @DisplayName("Deve aplicar pausa padrão de 12:00 às 13:00 e impedir agendamento fora do expediente ou na pausa")
    void deveImpedirAgendamentoForaDoExpedienteOuNaPausa() {
        // Verifica que o barbeiro recém-instanciado já possui pausa padrão de 12:00 às 13:00
        assertEquals(java.time.LocalTime.of(12, 0), barbeiro.getHorarioInicioPausa());
        assertEquals(java.time.LocalTime.of(13, 0), barbeiro.getHorarioFimPausa());

        barbeiro.setHorarioInicioExpediente(java.time.LocalTime.of(9, 0));
        barbeiro.setHorarioFimExpediente(java.time.LocalTime.of(18, 0));

        when(clienteService.buscarPorId(1L)).thenReturn(Optional.of(cliente));
        when(barbeiroService.buscarPorIdComLock(1L)).thenReturn(Optional.of(barbeiro));
        when(servicoService.buscarPorIds(any())).thenReturn(java.util.List.of(servico));

        // 1. Tentativa antes do início do expediente (08:00 quando abre às 09:00)
        LocalDateTime antesExpediente = LocalDateTime.now().plusDays(1).withHour(8).withMinute(0);
        AgendamentoDTO dtoFora = new AgendamentoDTO(1L, 1L, 1L, antesExpediente);
        BusinessRuleException exFora = assertThrows(BusinessRuleException.class, () -> agendamentoService.agendar(dtoFora));
        assertTrue(exFora.getMessage().contains("fora do expediente"));

        // 2. Tentativa colidindo com a pausa padrão de almoço (12:00 às 12:40 quando pausa padrão é 12:00–13:00)
        LocalDateTime durantePausaPadrao = LocalDateTime.now().plusDays(1).withHour(12).withMinute(0);
        AgendamentoDTO dtoPausa = new AgendamentoDTO(1L, 1L, 1L, durantePausaPadrao);
        BusinessRuleException exPausa = assertThrows(BusinessRuleException.class, () -> agendamentoService.agendar(dtoPausa));
        assertTrue(exPausa.getMessage().contains("pausa/almoço"));

        // 3. Gestor altera a pausa do barbeiro para 13:00 às 14:00 -> o horário de 12:00 passa a ser permitido e 13:00 bloqueado
        barbeiro.setHorarioInicioPausa(java.time.LocalTime.of(13, 0));
        barbeiro.setHorarioFimPausa(java.time.LocalTime.of(14, 0));

        LocalDateTime duranteNovaPausa = LocalDateTime.now().plusDays(1).withHour(13).withMinute(0);
        AgendamentoDTO dtoNovaPausa = new AgendamentoDTO(1L, 1L, 1L, duranteNovaPausa);
        BusinessRuleException exNovaPausa = assertThrows(BusinessRuleException.class, () -> agendamentoService.agendar(dtoNovaPausa));
        assertTrue(exNovaPausa.getMessage().contains("13:00 às 14:00"));

        verify(agendamentoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve excluir slots do intervalo de pausa ao calcular horários disponíveis do barbeiro")
    void deveExcluirIntervaloDePausaNosHorariosDisponiveis() {
        barbeiro.setHorarioInicioExpediente(java.time.LocalTime.of(9, 0));
        barbeiro.setHorarioFimExpediente(java.time.LocalTime.of(14, 0));
        barbeiro.setHorarioInicioPausa(java.time.LocalTime.of(12, 0));
        barbeiro.setHorarioFimPausa(java.time.LocalTime.of(13, 0));

        ServicoModel servico30Min = ServicoModel.builder()
                .id(2L).nome("Corte Rápido").duracaoMinutos(30).preco(new BigDecimal("35.00")).ativo(true).build();

        when(servicoService.buscarPorIds(any())).thenReturn(java.util.List.of(servico30Min));
        when(barbeiroService.buscarPorId(1L)).thenReturn(Optional.of(barbeiro));
        when(agendamentoRepository.findByBarbeiroIdAndPeriodoAndStatus(eq(1L), any(), any(), eq(StatusAgendamento.AGENDADO)))
                .thenReturn(java.util.List.of());

        java.util.List<java.time.LocalTime> slots = agendamentoService.calcularHorariosDisponiveis(
                1L, 2L, java.time.LocalDate.now().plusDays(2));

        assertTrue(slots.contains(java.time.LocalTime.of(9, 0)));
        assertTrue(slots.contains(java.time.LocalTime.of(11, 30)));
        assertFalse(slots.contains(java.time.LocalTime.of(12, 0)), "Slot 12:00 deve estar bloqueado pela pausa");
        assertFalse(slots.contains(java.time.LocalTime.of(12, 30)), "Slot 12:30 deve estar bloqueado pela pausa");
        assertTrue(slots.contains(java.time.LocalTime.of(13, 0)));
        assertTrue(slots.contains(java.time.LocalTime.of(13, 30)));
    }

    @Test
    @DisplayName("Deve registrar ausência (NAO_COMPARECEU / No-Show) sem gerar histórico financeiro")
    void deveRegistrarNaoCompareceuSemGerarHistoricoFinanceiro() {
        AgendamentoModel agendamento = AgendamentoModel.builder()
                .id(30L)
                .cliente(cliente)
                .barbeiro(barbeiro)
                .servico(servico)
                .dataHora(LocalDateTime.now().minusMinutes(15))
                .status(StatusAgendamento.AGENDADO)
                .build();

        when(agendamentoRepository.findByIdWithLock(30L)).thenReturn(Optional.of(agendamento));
        when(agendamentoRepository.save(any(AgendamentoModel.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AgendamentoModel resultado = agendamentoService.marcarNaoCompareceu(
                30L, "carlos@barber.com", false, "Cliente não apareceu após 20min de tolerância");

        assertEquals(StatusAgendamento.NAO_COMPARECEU, resultado.getStatus());
        assertTrue(resultado.getNotaAlteracao().contains("No-Show registrado pelo Barbeiro"));
        verify(historicoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve agendar múltiplos serviços (carrinho) em lote sem N+1 somando duração total e preço automaticamente")
    void deveAgendarMultiplosServicosSomandoDuracaoEPreco() {
        ServicoModel servicoBarba = ServicoModel.builder()
                .id(2L).nome("Barba Terapia").duracaoMinutos(30).preco(new BigDecimal("35.00")).ativo(true).build();

        AgendamentoDTO dto = new AgendamentoDTO(
                1L, 1L, 1L, java.util.List.of(1L, 2L), horarioFuturo, null, null);

        when(clienteService.buscarPorId(1L)).thenReturn(Optional.of(cliente));
        when(barbeiroService.buscarPorIdComLock(1L)).thenReturn(Optional.of(barbeiro));
        when(servicoService.buscarPorIds(any())).thenReturn(java.util.List.of(servico, servicoBarba));
        when(agendamentoRepository.existsByClienteIdAndBarbeiroIdAndDiaLimit(eq(1L), eq(1L), any(), any(), eq(StatusAgendamento.AGENDADO))).thenReturn(false);
        when(agendamentoRepository.existsConflitoHorarioBarbeiro(eq(1L), eq(horarioFuturo), eq(horarioFuturo.plusMinutes(70)), eq(StatusAgendamento.AGENDADO))).thenReturn(false);
        when(agendamentoRepository.save(any(AgendamentoModel.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AgendamentoModel resultado = agendamentoService.agendar(dto);

        assertNotNull(resultado);
        assertEquals(new BigDecimal("80.00"), resultado.getPreco());
        assertEquals(70, resultado.getDuracaoTotalMinutos());
        assertEquals("Corte Degrade + Barba Terapia", resultado.getDescricaoServicos());
        assertEquals(horarioFuturo.plusMinutes(70), resultado.getDataHoraFim());
        verify(servicoService, times(1)).buscarPorIds(any());
        verify(servicoService, never()).buscarPorId(any());
    }

    @Test
    @DisplayName("Deve bloquear agendamento e ocultar slots quando houver bloqueio pontual de agenda/folga do barbeiro")
    void deveRespeitarBloqueioPontualDeAgenda() {
        AgendamentoDTO dto = new AgendamentoDTO(1L, 1L, 1L, horarioFuturo);

        when(clienteService.buscarPorId(1L)).thenReturn(Optional.of(cliente));
        when(barbeiroService.buscarPorIdComLock(1L)).thenReturn(Optional.of(barbeiro));
        when(servicoService.buscarPorIds(any())).thenReturn(java.util.List.of(servico));
        when(bloqueioAgendaRepository.existsConflitoBloqueio(eq(1L), eq(horarioFuturo), eq(horarioFuturo.plusMinutes(40)))).thenReturn(true);

        ConflictException ex = assertThrows(ConflictException.class, () -> agendamentoService.agendar(dto));
        assertTrue(ex.getMessage().contains("não está disponível neste horário"));

        // Verifica também que calcularHorariosDisponiveis oculta o intervalo bloqueado (ex: 15:00 às 16:00)
        java.time.LocalDate dataFutura = java.time.LocalDate.now().plusDays(2);
        dev.vitor.barbearia.ProjetoBarber.barbeiro.BloqueioAgendaModel bloqueio =
                dev.vitor.barbearia.ProjetoBarber.barbeiro.BloqueioAgendaModel.builder()
                        .id(1L)
                        .barbeiro(barbeiro)
                        .dataHoraInicio(dataFutura.atTime(15, 0))
                        .dataHoraFim(dataFutura.atTime(16, 0))
                        .motivo("Consulta médica")
                        .build();

        when(barbeiroService.buscarPorId(1L)).thenReturn(Optional.of(barbeiro));
        when(agendamentoRepository.findByBarbeiroIdAndPeriodoAndStatus(eq(1L), any(), any(), eq(StatusAgendamento.AGENDADO)))
                .thenReturn(java.util.List.of());
        when(bloqueioAgendaRepository.findByBarbeiroIdNoPeriodo(eq(1L), any(), any()))
                .thenReturn(java.util.List.of(bloqueio));

        java.util.List<java.time.LocalTime> slots = agendamentoService.calcularHorariosDisponiveis(
                1L, java.util.List.of(1L), dataFutura);

        assertFalse(slots.contains(java.time.LocalTime.of(15, 0)), "Slot 15:00 deve estar oculto pelo bloqueio");
        assertFalse(slots.contains(java.time.LocalTime.of(15, 30)), "Slot 15:30 deve estar oculto pelo bloqueio");
        assertTrue(slots.contains(java.time.LocalTime.of(16, 0)), "Slot 16:00 após o bloqueio deve estar livre");
    }

    @Test
    @DisplayName("Fase 4 [NEW-UX-01]: Deve enriquecer página de agendamentos em lote com selo de fidelidade e contagem de faltas sem N+1")
    void deveEnriquecerPaginaComIndicadoresEmLoteSemNPlusOne() {
        AgendamentoModel agendamentoCadastrado = AgendamentoModel.builder()
                .id(101L)
                .cliente(cliente)
                .barbeiro(barbeiro)
                .servico(servico)
                .dataHora(horarioFuturo)
                .dataHoraFim(horarioFuturo.plusMinutes(40))
                .preco(new BigDecimal("45.00"))
                .duracaoTotalMinutos(40)
                .status(StatusAgendamento.AGENDADO)
                .build();

        AgendamentoModel agendamentoAvulso = AgendamentoModel.builder()
                .id(102L)
                .cliente(null)
                .nomeNaoUsuario("Visitante Balcão")
                .telefoneNaoUsuario("11900001111")
                .barbeiro(barbeiro)
                .servico(servico)
                .dataHora(horarioFuturo.plusHours(1))
                .dataHoraFim(horarioFuturo.plusHours(1).plusMinutes(40))
                .preco(new BigDecimal("45.00"))
                .duracaoTotalMinutos(40)
                .status(StatusAgendamento.AGENDADO)
                .build();

        var pageable = org.springframework.data.domain.PageRequest.of(0, 10);
        var page = new org.springframework.data.domain.PageImpl<>(
                java.util.List.of(agendamentoCadastrado, agendamentoAvulso), pageable, 2);

        when(agendamentoRepository.findAll(pageable)).thenReturn(page);
        when(historicoRepository.countConcluidosPorClienteIds(java.util.Set.of(1L)))
                .thenReturn(java.util.Collections.singletonList(new Object[]{1L, 9L}));
        when(agendamentoRepository.countPorClienteIdsEStatus(java.util.Set.of(1L), StatusAgendamento.NAO_COMPARECEU))
                .thenReturn(java.util.Collections.singletonList(new Object[]{1L, 2L}));

        var resultado = agendamentoService.listarTodosDTO(pageable);

        assertEquals(2, resultado.getContent().size());

        AgendamentoResponseDTO dtoCadastrado = resultado.getContent().get(0);
        assertEquals(9L, dtoCadastrado.clienteTotalConcluidos());
        assertEquals(2L, dtoCadastrado.clienteFaltasCount());
        assertTrue(dtoCadastrado.clienteElegivelDescontoFidelidade(),
                "Cliente com 9 cortes concluídos (próximo ao 10º) deve ser elegível ao destaque de fidelidade");

        AgendamentoResponseDTO dtoAvulso = resultado.getContent().get(1);
        assertTrue(dtoAvulso.isNaoUsuario());
        assertEquals(0L, dtoAvulso.clienteTotalConcluidos());
        assertEquals(0L, dtoAvulso.clienteFaltasCount());
        assertFalse(dtoAvulso.clienteElegivelDescontoFidelidade());

        verify(historicoRepository, times(1)).countConcluidosPorClienteIds(java.util.Set.of(1L));
        verify(agendamentoRepository, times(1)).countPorClienteIdsEStatus(java.util.Set.of(1L), StatusAgendamento.NAO_COMPARECEU);
    }

    @Test
    @DisplayName("Não deve entrar em loop infinito na meia-noite e deve deduplicar servicoIds repetidos na disponibilidade")
    void deveEvitarLoopInfinitoNaMeiaNoiteEDeduplicarServicoIds() {
        barbeiro.setHorarioInicioExpediente(java.time.LocalTime.of(22, 0));
        barbeiro.setHorarioFimExpediente(java.time.LocalTime.of(23, 30));
        barbeiro.setHorarioInicioPausa(null);
        barbeiro.setHorarioFimPausa(null);

        ServicoModel servicoLongo = ServicoModel.builder()
                .id(10L).nome("Combo Longo").duracaoMinutos(120).preco(new BigDecimal("100.00")).ativo(true).build();

        when(barbeiroService.buscarPorId(1L)).thenReturn(Optional.of(barbeiro));
        when(servicoService.buscarPorIds(java.util.Set.of(10L))).thenReturn(java.util.List.of(servicoLongo));
        when(agendamentoRepository.findByBarbeiroIdAndPeriodoAndStatus(eq(1L), any(), any(), eq(StatusAgendamento.AGENDADO)))
                .thenReturn(java.util.List.of());

        java.util.List<Long> duplicados = java.util.Collections.nCopies(12, 10L);

        java.util.List<java.time.LocalTime> slots = assertTimeoutPreemptively(
                java.time.Duration.ofSeconds(2),
                () -> agendamentoService.calcularHorariosDisponiveis(1L, duplicados, java.time.LocalDate.now().plusDays(2))
        );

        assertTrue(slots.isEmpty(), "Combo de 120min em expediente de 90min (22:00-23:30) não deve gerar slots nem entrar em loop");
        verify(servicoService, times(1)).buscarPorIds(java.util.Set.of(10L));
    }

    @Test
    @DisplayName("Deve rejeitar consulta de disponibilidade para barbeiro inativo/inexistente e excesso de serviços únicos")
    void deveRejeitarBarbeiroInativoOuInexistenteEExcessoDeServicos() {
        when(barbeiroService.buscarPorId(99L)).thenReturn(Optional.empty());
        assertThrows(dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException.class,
                () -> agendamentoService.calcularHorariosDisponiveis(99L, java.util.List.of(1L), java.time.LocalDate.now().plusDays(1)));

        barbeiro.setAtivo(false);
        when(barbeiroService.buscarPorId(1L)).thenReturn(Optional.of(barbeiro));
        assertThrows(dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException.class,
                () -> agendamentoService.calcularHorariosDisponiveis(1L, java.util.List.of(1L), java.time.LocalDate.now().plusDays(1)));

        barbeiro.setAtivo(true);
        java.util.List<Long> onzeServicosUnicos = java.util.List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L, 11L);
        assertThrows(BusinessRuleException.class,
                () -> agendamentoService.calcularHorariosDisponiveis(1L, onzeServicosUnicos, java.time.LocalDate.now().plusDays(1)));
    }

    @Test
    @DisplayName("Usuário comum sem permissão de staff não pode agendar informando nomeNaoUsuario nem sem e-mail autenticado")
    void clienteComumNaoPodeAgendarComNomeSemLogin() {
        AgendamentoDTO dtoAvulso = new AgendamentoDTO(null, 1L, 1L, horarioFuturo, "Walk-in Cliente", "11999990000");

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> agendamentoService.agendar(dtoAvulso, "joao@barber.com", false));

        AgendamentoDTO dtoSemLogin = new AgendamentoDTO(1L, 1L, 1L, horarioFuturo);
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> agendamentoService.agendar(dtoSemLogin, null, false));
    }

    @Test
    @DisplayName("Deve registrar descontoFidelidadeAplicado apenas no 10º atendimento e nunca no 11º")
    void deveRegistrarDescontoFidelidadeApenasNoDecimoAtendimento() {
        AgendamentoModel decimo = AgendamentoModel.builder()
                .id(40L)
                .cliente(cliente)
                .barbeiro(barbeiro)
                .servico(servico)
                .dataHora(LocalDateTime.now().minusMinutes(30))
                .preco(new BigDecimal("45.00"))
                .status(StatusAgendamento.AGENDADO)
                .build();

        when(agendamentoRepository.findByIdWithLock(40L)).thenReturn(Optional.of(decimo));
        when(historicoRepository.existsByAgendamentoId(40L)).thenReturn(false);
        when(historicoRepository.countByClienteId(1L)).thenReturn(9L);
        when(historicoRepository.save(any(AtendimentoHistoricoModel.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AtendimentoHistoricoModel hist10 = agendamentoService.concluirAtendimento(
                40L, "carlos@barber.com", false, new ConcluirAtendimentoDTO(BigDecimal.ZERO, FormaPagamento.PIX));
        assertTrue(Boolean.TRUE.equals(hist10.getDescontoFidelidadeAplicado()),
                "Ao completar 9 atendimentos anteriores, o 10º deve registrar descontoFidelidadeAplicado = true");

        // 11º atendimento (já possui 10 concluídos no histórico): não pode ser elegível novamente
        AgendamentoModel decimoPrimeiro = AgendamentoModel.builder()
                .id(41L)
                .cliente(cliente)
                .barbeiro(barbeiro)
                .servico(servico)
                .dataHora(LocalDateTime.now().minusMinutes(20))
                .preco(new BigDecimal("45.00"))
                .status(StatusAgendamento.AGENDADO)
                .build();

        when(agendamentoRepository.findByIdWithLock(41L)).thenReturn(Optional.of(decimoPrimeiro));
        when(historicoRepository.existsByAgendamentoId(41L)).thenReturn(false);
        when(historicoRepository.countByClienteId(1L)).thenReturn(10L);

        AtendimentoHistoricoModel hist11 = agendamentoService.concluirAtendimento(
                41L, "carlos@barber.com", false, new ConcluirAtendimentoDTO(new BigDecimal("45.00"), FormaPagamento.PIX));
        assertFalse(Boolean.TRUE.equals(hist11.getDescontoFidelidadeAplicado()),
                "No 11º atendimento (10 anteriores), o desconto NÃO pode se repetir");

        decimoPrimeiro.setStatus(StatusAgendamento.AGENDADO);
        assertThrows(BusinessRuleException.class, () -> agendamentoService.concluirAtendimento(
                41L, "carlos@barber.com", false, new ConcluirAtendimentoDTO(BigDecimal.ZERO, FormaPagamento.PIX, true)));
    }

    @Test
    @DisplayName("Deve normalizar e-mail e usar consulta case-insensitive ao listar agendamentos")
    void deveNormalizarEmailAoListarAgendamentos() {
        var pageable = org.springframework.data.domain.PageRequest.of(0, 10);
        var asc = org.springframework.data.domain.PageRequest.of(0, 10,
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.ASC, "dataHora"));
        var desc = org.springframework.data.domain.PageRequest.of(0, 10,
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "dataHora"));
        when(agendamentoRepository.findByBarbeiroEmailIgnoreCase("carlos@barber.com", asc))
                .thenReturn(org.springframework.data.domain.Page.empty(asc));
        when(agendamentoRepository.findByClienteEmailIgnoreCase("joao@barber.com", desc))
                .thenReturn(org.springframework.data.domain.Page.empty(desc));

        agendamentoService.listarPorBarbeiroEmailDTO("  CARLOS@Barber.COM  ", pageable);
        agendamentoService.listarPorClienteEmailDTO("  JoAo@Barber.Com ", pageable);

        // Sem ?sort= explícito, a ordem padrão é aplicada no Pageable (e não fixada na query).
        verify(agendamentoRepository).findByBarbeiroEmailIgnoreCase("carlos@barber.com", asc);
        verify(agendamentoRepository).findByClienteEmailIgnoreCase("joao@barber.com", desc);
    }

    @Test
    @DisplayName("Sort explícito do cliente (?sort=) deve prevalecer sobre a ordem padrão")
    void sortExplicitoDevePrevalecer() {
        var sorted = org.springframework.data.domain.PageRequest.of(0, 10,
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.ASC, "status"));
        assertEquals(sorted, AgendamentoService.comOrdenacaoPadrao(sorted,
                org.springframework.data.domain.Sort.by("dataHora")));
    }

    @Test
    @DisplayName("Deve retornar agendamento existente em retry com mesma Idempotency-Key e rejeitar chave acima de 128 caracteres")
    void deveRespeitarIdempotencyKeyEmRetriesDeAgendamento() {
        AgendamentoDTO dto = new AgendamentoDTO(1L, 1L, 1L, horarioFuturo);
        AgendamentoModel existente = AgendamentoModel.builder()
                .id(777L)
                .cliente(cliente)
                .barbeiro(barbeiro)
                .servico(servico)
                .dataHora(horarioFuturo)
                .dataHoraFim(horarioFuturo.plusMinutes(40))
                .status(StatusAgendamento.AGENDADO)
                .build();

        when(agendamentoRepository.findByIdempotencyKey(any())).thenReturn(Optional.of(existente));

        AgendamentoModel resultado = agendamentoService.agendar(dto, "joao@barber.com", false, "retry-key-4g-001");

        assertEquals(777L, resultado.getId());
        verify(agendamentoRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());

        String chaveGigante = "k".repeat(129);
        assertThrows(BusinessRuleException.class,
                () -> agendamentoService.agendar(dto, "joao@barber.com", false, chaveGigante));
    }

    @Test
    @DisplayName("Autoagendamento do cliente: rejeita data além da janela máxima e horário fora da grade de 30 minutos")
    void deveRejeitarAutoagendamentoForaDaJanelaOuDaGrade() {
        when(clienteService.buscarPorEmail("joao@barber.com")).thenReturn(Optional.of(cliente));

        LocalDateTime muitoDistante = LocalDateTime.now().plusDays(90).withHour(14).withMinute(0);
        BusinessRuleException exJanela = assertThrows(BusinessRuleException.class,
                () -> agendamentoService.agendar(new AgendamentoDTO(null, 1L, 1L, muitoDistante), "joao@barber.com", false));
        assertTrue(exJanela.getMessage().contains("45 dias"));

        LocalDateTime foraDaGrade = horarioFuturo.withMinute(7);
        BusinessRuleException exGrade = assertThrows(BusinessRuleException.class,
                () -> agendamentoService.agendar(new AgendamentoDTO(null, 1L, 1L, foraDaGrade), "joao@barber.com", false));
        assertTrue(exGrade.getMessage().contains("Horário inválido"));

        verify(barbeiroService, never()).buscarPorIdComLock(any());
        verify(agendamentoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Autoagendamento do cliente: bloqueia quando já existem 2 agendamentos futuros em aberto (antiabuso)")
    void deveBloquearAutoagendamentoAcimaDoLimiteDeFuturos() {
        when(clienteService.buscarPorEmail("joao@barber.com")).thenReturn(Optional.of(cliente));
        when(barbeiroService.buscarPorIdComLock(1L)).thenReturn(Optional.of(barbeiro));
        when(servicoService.buscarPorIds(any())).thenReturn(java.util.List.of(servico));
        when(agendamentoRepository.existsByClienteIdAndBarbeiroIdAndDiaLimit(eq(1L), eq(1L), any(), any(), eq(StatusAgendamento.AGENDADO))).thenReturn(false);
        when(agendamentoRepository.countByClienteIdAndStatusAndDataHoraAfter(eq(1L), eq(StatusAgendamento.AGENDADO), any())).thenReturn(2L);

        ConflictException ex = assertThrows(ConflictException.class,
                () -> agendamentoService.agendar(new AgendamentoDTO(null, 1L, 1L, horarioFuturo), "joao@barber.com", false));

        assertTrue(ex.getMessage().contains("máximo de 2"));
        verify(agendamentoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Balcão (Barbeiro/Gestor) não é afetado pelos limites antiabuso do autoagendamento")
    void naoDeveAplicarLimitesAntiabusoNoBalcao() {
        LocalDateTime distante = LocalDateTime.now().plusDays(90).withHour(14).withMinute(0);
        AgendamentoDTO dto = new AgendamentoDTO(1L, 1L, 1L, distante);

        when(clienteService.buscarPorId(1L)).thenReturn(Optional.of(cliente));
        when(barbeiroService.buscarPorIdComLock(1L)).thenReturn(Optional.of(barbeiro));
        when(servicoService.buscarPorIds(any())).thenReturn(java.util.List.of(servico));
        when(agendamentoRepository.save(any(AgendamentoModel.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AgendamentoModel resultado = agendamentoService.agendar(dto, "gestor@barber.com", true);

        assertNotNull(resultado);
        verify(agendamentoRepository, never()).countByClienteIdAndStatusAndDataHoraAfter(any(), any(), any());
    }

    @Test
    @DisplayName("Deve lançar ConflictException (409) em transições de estado inválidas (cancelar já cancelado/concluído, concluir não-agendado)")
    void deveLancarConflictExceptionEmTransicoesDeEstadoInvalidas() {
        AgendamentoModel cancelado = AgendamentoModel.builder()
                .id(80L)
                .barbeiro(barbeiro)
                .cliente(cliente)
                .dataHora(horarioFuturo)
                .status(StatusAgendamento.CANCELADO)
                .build();
        when(agendamentoRepository.findByIdWithLock(80L)).thenReturn(Optional.of(cancelado));

        assertThrows(ConflictException.class, () -> agendamentoService.cancelar(80L));
        assertThrows(ConflictException.class, () -> agendamentoService.marcarNaoCompareceu(80L, "carlos@barber.com", false, "Faltou"));
        assertThrows(ConflictException.class, () -> agendamentoService.concluirAtendimento(
                80L, "carlos@barber.com", false, new ConcluirAtendimentoDTO(new BigDecimal("45.00"), FormaPagamento.PIX)));
    }
}
