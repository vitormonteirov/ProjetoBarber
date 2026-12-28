package dev.vitor.barbearia.ProjetoBarber.agendamento;

import dev.vitor.barbearia.ProjetoBarber.config.TimeConfig;
import dev.vitor.barbearia.ProjetoBarber.agendamento.event.AgendamentoCanceladoEvent;
import dev.vitor.barbearia.ProjetoBarber.agendamento.event.AgendamentoCriadoEvent;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroModel;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroService;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BloqueioAgendaModel;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BloqueioAgendaRepository;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteModel;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteService;
import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ConflictException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException;
import dev.vitor.barbearia.ProjetoBarber.expediente.ExpedienteService;
import dev.vitor.barbearia.ProjetoBarber.expediente.JornadaDia;
import dev.vitor.barbearia.ProjetoBarber.fidelidade.FidelidadeClienteDTO;
import dev.vitor.barbearia.ProjetoBarber.fidelidade.FidelidadePolicy;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoModel;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoRepository;
import dev.vitor.barbearia.ProjetoBarber.servico.ServicoModel;
import dev.vitor.barbearia.ProjetoBarber.servico.ServicoService;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteResponseDTO;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoResponseDTO;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AgendamentoService {

    private static final BigDecimal CEM = new BigDecimal("100");
    public static final int MAX_SERVICOS_POR_AGENDAMENTO = 10;
    private static final int MAX_IDS_BRUTOS_REQUISICAO = 50;
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 128;
    private static final int GRADE_HORARIOS_MINUTOS = 30;
    /** Janela padrão da agenda quando o período não é informado. */
    static final int AGENDA_DIAS_PASSADOS_PADRAO = 7;
    static final int AGENDA_DIAS_FUTUROS_PADRAO = 60;
    public static final int MAX_DIAS_PERIODO_AGENDA = 120;

    /**
     * Limites antiabuso aplicados somente ao autoagendamento do cliente (não ao balcão do Barbeiro/Gestor),
     * para impedir que poucas contas ocupem a agenda futura inteira.
     */
    @Value("${app.agendamento.max-futuros-por-cliente:2}")
    private int maxAgendamentosFuturosPorCliente = 2;

    @Value("${app.agendamento.janela-maxima-dias:45}")
    private int janelaMaximaDias = 45;

    private final AgendamentoRepository agendamentoRepository;
    private final ClienteService clienteService;
    private final BarbeiroService barbeiroService;
    private final ServicoService servicoService;
    private final ApplicationEventPublisher eventPublisher;
    private final AtendimentoHistoricoRepository historicoRepository;
    private final BloqueioAgendaRepository bloqueioAgendaRepository;
    private final AgendamentoMapper agendamentoMapper;
    private final FidelidadePolicy fidelidadePolicy;
    private final Clock clock;
    private final ExpedienteService expedienteService;

    /** Mapper sem estado (reaproveitado sem ampliar o construtor do serviço). */
    private static final dev.vitor.barbearia.ProjetoBarber.cliente.ClienteMapper CLIENTE_MAPPER =
            new dev.vitor.barbearia.ProjetoBarber.cliente.ClienteMapper();

    private static final Sort ORDEM_DATA_ASC = Sort.by(Sort.Direction.ASC, "dataHora");
    private static final Sort ORDEM_DATA_DESC = Sort.by(Sort.Direction.DESC, "dataHora");

    private LocalDateTime agoraBrasilia() {
        return LocalDateTime.now(clock != null ? clock : Clock.system(TimeConfig.ZONE_BRASILIA));
    }

    /**
     * A ordenação vem do Pageable (?sort= validado pelo PageableSortValidator). Sem sort explícito,
     * aplica a ordem padrão aqui, em vez de ORDER BY fixo na @Query/nome do método (que se sobrepunha
     * ao sort dinâmico do cliente).
     */
    static Pageable comOrdenacaoPadrao(Pageable pageable, Sort padrao) {
        if (pageable == null || pageable.isUnpaged() || pageable.getSort().isSorted()) {
            return pageable;
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), padrao);
    }

    @Transactional(readOnly = true)
    public FidelidadeClienteDTO obterFidelidadePorEmail(String email) {
        FidelidadePolicy policy = fidelidadePolicy != null ? fidelidadePolicy : new FidelidadePolicy();
        ClienteModel cliente = clienteService.buscarPorEmail(email).orElse(null);
        if (cliente == null) {
            return policy.construirResumo(null, email, 0L, 0L);
        }
        long concluidos = historicoRepository.countByClienteId(cliente.getId());
        long faltas = agendamentoRepository.countByClienteIdAndStatus(cliente.getId(), StatusAgendamento.NAO_COMPARECEU);
        return policy.construirResumo(cliente.getId(), cliente.getNome(), concluidos, faltas);
    }

    /**
     * Exporta dados pessoais do titular autenticado em formato estruturado (LGPD art. 18, II e V).
     */
    @Transactional(readOnly = true)
    public DadosTitularLgpdDTO exportarDadosTitularLgpd(String email) {
        ClienteModel cliente = clienteService.buscarPorEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Perfil de cliente não encontrado."));

        ClienteResponseDTO perfil = CLIENTE_MAPPER.toResponseDTO(cliente);
        FidelidadeClienteDTO fidelidade = obterFidelidadePorEmail(email);
        List<AgendamentoResponseDTO> agendamentos = agendamentoRepository
                .findByClienteIdOrderByDataHoraDesc(cliente.getId())
                .stream()
                .map(agendamentoMapper::toResponseDTO)
                .toList();
        // Visão do titular: sem comissão do barbeiro nem e-mail de quem concluiu (dados de terceiros).
        List<DadosTitularLgpdDTO.AtendimentoTitularDTO> historico = historicoRepository
                .findByClienteIdOrderByDataHoraAtendimentoDesc(cliente.getId())
                .stream()
                .map(DadosTitularLgpdDTO.AtendimentoTitularDTO::from)
                .toList();

        Clock effectiveClock = clock != null ? clock : Clock.system(TimeConfig.ZONE_BRASILIA);
        return new DadosTitularLgpdDTO(Instant.now(effectiveClock), perfil, fidelidade, agendamentos, historico);
    }

    @Transactional(readOnly = true)
    public Page<AgendamentoModel> listarTodos(Pageable pageable) {
        return agendamentoRepository.findAll(pageable);
    }

    @Transactional(readOnly = true)
    public Page<AgendamentoModel> listarPorStatus(StatusAgendamento status, Pageable pageable) {
        return agendamentoRepository.findPageByStatus(status, comOrdenacaoPadrao(pageable, ORDEM_DATA_ASC));
    }

    @Transactional(readOnly = true)
    public Page<AgendamentoModel> listarPorBarbeiroEmail(String email, Pageable pageable) {
        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(email);
        if (emailNormalizado == null) {
            return Page.empty(pageable);
        }
        return agendamentoRepository.findByBarbeiroEmailIgnoreCase(emailNormalizado, comOrdenacaoPadrao(pageable, ORDEM_DATA_ASC));
    }

    @Transactional(readOnly = true)
    public Page<AgendamentoModel> listarPorClienteEmail(String email, Pageable pageable) {
        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(email);
        if (emailNormalizado == null) {
            return Page.empty(pageable);
        }
        return agendamentoRepository.findByClienteEmailIgnoreCase(emailNormalizado, comOrdenacaoPadrao(pageable, ORDEM_DATA_DESC));
    }

    @Transactional(readOnly = true)
    public Page<AgendamentoResponseDTO> listarTodosDTO(Pageable pageable) {
        return enriquecerPaginaComIndicadores(agendamentoRepository.findAll(pageable));
    }

    @Transactional(readOnly = true)
    public Page<AgendamentoResponseDTO> listarPorStatusDTO(StatusAgendamento status, Pageable pageable) {
        return enriquecerPaginaComIndicadores(agendamentoRepository.findPageByStatus(status, comOrdenacaoPadrao(pageable, ORDEM_DATA_ASC)));
    }

    @Transactional(readOnly = true)
    public Page<AgendamentoResponseDTO> listarPorBarbeiroEmailDTO(String email, Pageable pageable) {
        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(email);
        if (emailNormalizado == null) {
            return Page.empty(pageable);
        }
        return enriquecerPaginaComIndicadores(
                agendamentoRepository.findByBarbeiroEmailIgnoreCase(emailNormalizado, comOrdenacaoPadrao(pageable, ORDEM_DATA_ASC)));
    }

    @Transactional(readOnly = true)
    public Page<AgendamentoResponseDTO> listarPorClienteEmailDTO(String email, Pageable pageable) {
        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(email);
        if (emailNormalizado == null) {
            return Page.empty(pageable);
        }
        return enriquecerPaginaComIndicadores(
                agendamentoRepository.findByClienteEmailIgnoreCase(emailNormalizado, comOrdenacaoPadrao(pageable, ORDEM_DATA_DESC)));
    }

    /**
     * Agenda do barbeiro em um período (datas inclusivas). O filtro de período/status é aplicado no
     * banco ANTES da paginação; sem período informado usa a janela padrão (7 dias atrás até 60 dias
     * à frente), que inclui atendimentos recentes ainda não fechados.
     */
    @Transactional(readOnly = true)
    public Page<AgendamentoResponseDTO> listarAgendaBarbeiroNoPeriodoDTO(
            String email, LocalDate de, LocalDate ate, StatusAgendamento status, Pageable pageable) {
        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(email);
        if (emailNormalizado == null) {
            return Page.empty(pageable);
        }
        PeriodoAgenda periodo = resolverPeriodoAgenda(de, ate);
        Page<AgendamentoModel> page = status != null
                ? agendamentoRepository.findAgendaBarbeiroNoPeriodoEStatus(emailNormalizado, periodo.inicio(), periodo.fimExclusivo(), status, comOrdenacaoPadrao(pageable, ORDEM_DATA_ASC))
                : agendamentoRepository.findAgendaBarbeiroNoPeriodo(emailNormalizado, periodo.inicio(), periodo.fimExclusivo(), comOrdenacaoPadrao(pageable, ORDEM_DATA_ASC));
        return enriquecerPaginaComIndicadores(page);
    }

    /** Agenda geral (Gestor) em um período (datas inclusivas), com status opcional. */
    @Transactional(readOnly = true)
    public Page<AgendamentoResponseDTO> listarNoPeriodoDTO(
            LocalDate de, LocalDate ate, StatusAgendamento status, Pageable pageable) {
        PeriodoAgenda periodo = resolverPeriodoAgenda(de, ate);
        Page<AgendamentoModel> page = status != null
                ? agendamentoRepository.findNoPeriodoEStatus(periodo.inicio(), periodo.fimExclusivo(), status, comOrdenacaoPadrao(pageable, ORDEM_DATA_ASC))
                : agendamentoRepository.findNoPeriodo(periodo.inicio(), periodo.fimExclusivo(), comOrdenacaoPadrao(pageable, ORDEM_DATA_ASC));
        return enriquecerPaginaComIndicadores(page);
    }

    private record PeriodoAgenda(LocalDateTime inicio, LocalDateTime fimExclusivo) {}

    private PeriodoAgenda resolverPeriodoAgenda(LocalDate de, LocalDate ate) {
        LocalDate hoje = agoraBrasilia().toLocalDate();
        LocalDate inicio = de != null ? de : hoje.minusDays(AGENDA_DIAS_PASSADOS_PADRAO);
        LocalDate fim = ate != null ? ate : hoje.plusDays(AGENDA_DIAS_FUTUROS_PADRAO);
        if (fim.isBefore(inicio)) {
            throw new BusinessRuleException("A data final do período deve ser igual ou posterior à data inicial.");
        }
        if (java.time.temporal.ChronoUnit.DAYS.between(inicio, fim) > MAX_DIAS_PERIODO_AGENDA) {
            throw new BusinessRuleException(
                    "O período consultado pode ter no máximo " + MAX_DIAS_PERIODO_AGENDA + " dias.");
        }
        return new PeriodoAgenda(inicio.atStartOfDay(), fim.plusDays(1).atStartOfDay());
    }

    private Page<AgendamentoResponseDTO> enriquecerPaginaComIndicadores(Page<AgendamentoModel> page) {
        if (page.isEmpty()) {
            return page.map(agendamentoMapper::toResponseDTO);
        }

        Set<Long> clienteIds = page.getContent().stream()
                .map(AgendamentoModel::getCliente)
                .filter(Objects::nonNull)
                .map(ClienteModel::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        if (clienteIds.isEmpty()) {
            return page.map(agendamentoMapper::toResponseDTO);
        }

        Map<Long, Long> concluidosPorCliente = toCountMap(historicoRepository.countConcluidosPorClienteIds(clienteIds));
        Map<Long, Long> faltasPorCliente = toCountMap(agendamentoRepository.countPorClienteIdsEStatus(
                clienteIds, StatusAgendamento.NAO_COMPARECEU));

        return agendamentoMapper.toResponseDTOPage(page, concluidosPorCliente, faltasPorCliente);
    }

    private Map<Long, Long> toCountMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        if (rows == null) return map;
        for (Object[] row : rows) {
            if (row != null && row.length >= 2 && row[0] != null && row[1] != null) {
                map.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
            }
        }
        return map;
    }

    @Transactional
    public AgendamentoModel agendar(AgendamentoDTO dto) {
        return agendar(dto, null, true, null);
    }

    @Transactional
    public AgendamentoModel agendar(AgendamentoDTO dto, String emailSolicitante, boolean podeAgendarSemConta) {
        return agendar(dto, emailSolicitante, podeAgendarSemConta, null);
    }

    @Transactional
    public AgendamentoModel agendar(
            AgendamentoDTO dto,
            String emailSolicitante,
            boolean podeAgendarSemConta,
            String idempotencyKeyHeader) {
        ClienteModel cliente = null;

        String emailNormalizado = SecurityUtils.normalizeEmail(emailSolicitante);
        String idempotencyKeyEscopada = resolverChaveIdempotenciaEscopada(emailNormalizado, idempotencyKeyHeader);
        String idempotencyPayloadHash = idempotencyKeyEscopada != null
                ? calcularFingerprintAgendamento(dto, podeAgendarSemConta)
                : null;

        if (idempotencyKeyEscopada != null) {
            Optional<AgendamentoModel> existente = agendamentoRepository.findByIdempotencyKey(idempotencyKeyEscopada);
            if (existente.isPresent()) {
                return validarIdempotenciaExistente(existente.get(), idempotencyPayloadHash);
            }
        }

        if (!podeAgendarSemConta) {
            if (emailNormalizado == null) {
                throw new org.springframework.security.access.AccessDeniedException("Usuário não autenticado.");
            }
            if ((dto.nomeNaoUsuario() != null && !dto.nomeNaoUsuario().isBlank())
                    || (dto.telefoneNaoUsuario() != null && !dto.telefoneNaoUsuario().isBlank())) {
                throw new org.springframework.security.access.AccessDeniedException(
                        "Apenas barbeiros ou gestores podem agendar informando nome sem login.");
            }
            cliente = clienteService.buscarPorEmail(emailNormalizado)
                    .orElseGet(() -> {
                        if (dto.clienteId() != null) {
                            ClienteModel porId = clienteService.buscarPorId(dto.clienteId())
                                    .orElseThrow(() -> new ResourceNotFoundException("Cliente não encontrado com ID: " + dto.clienteId()));
                            String emailCliente = SecurityUtils.normalizeEmail(porId.getEmail());
                            if (emailCliente == null || !emailCliente.equals(emailNormalizado)) {
                                throw new org.springframework.security.access.AccessDeniedException(
                                        "Acesso negado: você só pode criar agendamentos para a sua própria conta.");
                            }
                            return porId;
                        }
                        throw new ResourceNotFoundException("Perfil de cliente não encontrado para o usuário autenticado.");
                    });
            if (dto.clienteId() != null && !dto.clienteId().equals(cliente.getId())) {
                throw new org.springframework.security.access.AccessDeniedException(
                        "Acesso negado: você só pode criar agendamentos para a sua própria conta.");
            }
            if (Boolean.FALSE.equals(cliente.getAtivo())) {
                throw new BusinessRuleException("Não é possível agendar para um cliente inativo.");
            }
            validarJanelaEGradeAutoagendamento(dto.dataHora());
        } else if (dto.clienteId() != null) {
            cliente = clienteService.buscarPorId(dto.clienteId())
                    .orElseThrow(() -> new ResourceNotFoundException("Cliente não encontrado com ID: " + dto.clienteId()));
            if (Boolean.FALSE.equals(cliente.getAtivo())) {
                throw new BusinessRuleException("Não é possível agendar para um cliente inativo.");
            }
        } else {
            // Reserva avulsa sem conta (permitida apenas para Barbeiro ou Gestor autenticados)
            if (dto.nomeNaoUsuario() == null || dto.nomeNaoUsuario().isBlank()) {
                throw new BusinessRuleException("Para reservas de clientes não cadastrados, o nome do cliente deve ser informado.");
            }
        }

        // Validação e bloqueio pessimista do Barbeiro para evitar concorrência e double booking
        BarbeiroModel barbeiro = barbeiroService.buscarPorIdComLock(dto.barbeiroId())
                .orElseThrow(() -> new ResourceNotFoundException("Barbeiro não encontrado com ID: " + dto.barbeiroId()));
        if (Boolean.FALSE.equals(barbeiro.getAtivo())) {
            throw new BusinessRuleException("O profissional selecionado não está disponível para agendamento.");
        }
        // Ordem de locks: barbeiro -> cliente. Revalida "ativo" já com o lock para não gravar uma reserva
        // para um cliente desativado em paralelo (o cancelamento em cascata já teria rodado).
        if (cliente != null && cliente.getId() != null) {
            clienteService.bloquearEValidarAtivo(cliente.getId());
        }

        // Re-verifica idempotência após o lock pessimista para absorver retries simultâneos com a mesma chave
        if (idempotencyKeyEscopada != null) {
            Optional<AgendamentoModel> existenteAposLock = agendamentoRepository.findByIdempotencyKey(idempotencyKeyEscopada);
            if (existenteAposLock.isPresent()) {
                return validarIdempotenciaExistente(existenteAposLock.get(), idempotencyPayloadHash);
            }
        }

        // Resolução de Serviço(s) em lote (evita N+1) — deduplica e limita quantidade por agendamento
        Set<Long> idsServicos = extrairServicosUnicosLimitados(dto.servicoIds(), dto.servicoId());
        if (idsServicos.isEmpty()) {
            throw new BusinessRuleException("Selecione pelo menos um serviço para realizar o agendamento.");
        }

        List<ServicoModel> servicosSelecionados = carregarServicosAtivosEmLote(idsServicos);
        ServicoModel servicoPrincipal = servicosSelecionados.get(0);
        int duracaoMinutos = servicosSelecionados.stream()
                .mapToInt(s -> s.getDuracaoMinutos() != null && s.getDuracaoMinutos() > 0 ? s.getDuracaoMinutos() : 30)
                .sum();
        BigDecimal preco = servicosSelecionados.stream()
                .map(s -> s.getPreco() != null ? s.getPreco() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        String descricaoServicos = truncarSeguro(servicosSelecionados.stream()
                .map(ServicoModel::getNome)
                .collect(Collectors.joining(" + ")), 500);

        LocalDateTime inicio = dto.dataHora();
        LocalDateTime fim = inicio.plusMinutes(duracaoMinutos);

        // Regra 0: Valida se o horário solicitado respeita o expediente e o intervalo de pausa do barbeiro
        validarDentroDoExpedienteEPausa(barbeiro, inicio, fim);

        // Regra 0.1: Verifica se há bloqueio pontual de agenda / folga para o barbeiro no intervalo
        if (bloqueioAgendaRepository != null
                && bloqueioAgendaRepository.existsConflitoBloqueio(dto.barbeiroId(), inicio, fim)) {
            throw new ConflictException("O profissional não está disponível neste horário. Escolha outro horário.");
        }

        // Regra 1: Limite diário de agendamento por dia do cliente com o mesmo barbeiro (apenas para cliente cadastrado)
        if (cliente != null) {
            LocalDateTime inicioDia = dto.dataHora().toLocalDate().atStartOfDay();
            LocalDateTime fimDiaExclusivo = dto.dataHora().toLocalDate().plusDays(1).atStartOfDay();

            boolean clienteJaAgendadoHoje = agendamentoRepository.existsByClienteIdAndBarbeiroIdAndDiaLimit(
                    cliente.getId(), dto.barbeiroId(), inicioDia, fimDiaExclusivo, StatusAgendamento.AGENDADO);

            if (clienteJaAgendadoHoje) {
                throw new ConflictException("Cliente já possui um agendamento marcado para este dia com este barbeiro.");
            }

            // Regra 1.1 (antiabuso): limite de agendamentos futuros em aberto no autoagendamento do cliente
            if (!podeAgendarSemConta) {
                long futurosEmAberto = agendamentoRepository.countByClienteIdAndStatusAndDataHoraAfter(
                        cliente.getId(), StatusAgendamento.AGENDADO, agoraBrasilia());
                if (futurosEmAberto >= maxAgendamentosFuturosPorCliente) {
                    throw new ConflictException(String.format(
                            "Você já possui %d agendamento(s) futuro(s) em aberto (máximo de %d). "
                                    + "Conclua ou cancele um deles para agendar novamente.",
                            futurosEmAberto, maxAgendamentosFuturosPorCliente));
                }
            }
        }

        // Regra 2: Barbeiro não pode ter agendamentos conflitantes no intervalo (Double Booking prevention)
        boolean conflitoHorario = agendamentoRepository.existsConflitoHorarioBarbeiro(
                dto.barbeiroId(), inicio, fim, StatusAgendamento.AGENDADO);

        if (conflitoHorario) {
            throw new ConflictException("Este horário acabou de ficar indisponível. Escolha outro horário.");
        }

        AgendamentoModel agendamento = AgendamentoModel.builder()
                .cliente(cliente)
                .barbeiro(barbeiro)
                .servico(servicoPrincipal)
                .servicos(servicosSelecionados)
                .descricaoServicos(descricaoServicos)
                .duracaoTotalMinutos(duracaoMinutos)
                .dataHora(inicio)
                .dataHoraFim(fim)
                .preco(preco)
                .status(StatusAgendamento.AGENDADO)
                .nomeNaoUsuario(podeAgendarSemConta && cliente == null ? dto.nomeNaoUsuario().trim() : null)
                .telefoneNaoUsuario(podeAgendarSemConta && cliente == null ? dto.telefoneNaoUsuario() : null)
                .idempotencyKey(idempotencyKeyEscopada)
                .idempotencyPayloadHash(idempotencyPayloadHash)
                .build();

        AgendamentoModel salvo = agendamentoRepository.save(agendamento);
        if (podeAgendarSemConta && emailNormalizado != null) {
            String emailBarbeiro = SecurityUtils.normalizeEmail(barbeiro.getEmail());
            if (emailBarbeiro != null && !emailBarbeiro.equals(emailNormalizado)) {
                // Regra de negócio intencional (balcão colaborativo): trilha de auditoria quando equipe agenda para outro barbeiro
                log.info("[AUDITORIA BALCAO] Agendamento id={} criado por {} na agenda do barbeiroId={} (avulso={}).",
                        salvo.getId(), SecurityUtils.maskEmail(emailNormalizado), barbeiro.getId(), cliente == null);
            }
        }
        eventPublisher.publishEvent(criarEventoCriacao(salvo));
        io.micrometer.core.instrument.Metrics.counter("barber.agendamentos.criados").increment();
        return salvo;
    }

    /**
     * Antiabuso do autoagendamento: impede reservas muito distantes (ocupação especulativa da agenda)
     * e horários fora da grade de 30 minutos (fragmentação da agenda, ex.: 10:07).
     */
    private void validarJanelaEGradeAutoagendamento(LocalDateTime dataHora) {
        LocalDateTime limite = agoraBrasilia().plusDays(janelaMaximaDias);
        if (dataHora.isAfter(limite)) {
            throw new BusinessRuleException(
                    "Agendamentos podem ser feitos com até " + janelaMaximaDias + " dias de antecedência.");
        }
        if (dataHora.getMinute() % GRADE_HORARIOS_MINUTOS != 0) {
            throw new BusinessRuleException(
                    "Horário inválido: escolha um dos horários disponíveis (intervalos de "
                            + GRADE_HORARIOS_MINUTOS + " minutos).");
        }
    }

    private AgendamentoModel validarIdempotenciaExistente(AgendamentoModel existente, String payloadHashAtual) {
        if (existente.getIdempotencyPayloadHash() != null
                && payloadHashAtual != null
                && !existente.getIdempotencyPayloadHash().equals(payloadHashAtual)) {
            throw new ConflictException(
                    "Este pedido já foi enviado com outros dados. Atualize a página e tente novamente.");
        }
        return existente;
    }

    private String calcularFingerprintAgendamento(AgendamentoDTO dto, boolean podeAgendarSemConta) {
        Set<Long> idsUnicos = extrairServicosUnicosLimitados(dto.servicoIds(), dto.servicoId());
        String servicosCanon = idsUnicos.stream()
                .sorted()
                .map(String::valueOf)
                .collect(Collectors.joining(","));
        String nomeCanon = podeAgendarSemConta && dto.nomeNaoUsuario() != null ? dto.nomeNaoUsuario().trim() : "";
        String telCanon = podeAgendarSemConta && dto.telefoneNaoUsuario() != null ? dto.telefoneNaoUsuario().trim() : "";
        String canonical = (dto.barbeiroId() != null ? dto.barbeiroId() : "")
                + "|" + (dto.clienteId() != null ? dto.clienteId() : "")
                + "|" + nomeCanon
                + "|" + telCanon
                + "|" + (dto.dataHora() != null ? dto.dataHora() : "")
                + "|" + servicosCanon;
        return sha256Hex(canonical);
    }

    private String resolverChaveIdempotenciaEscopada(String emailNormalizado, String idempotencyKeyHeader) {
        if (idempotencyKeyHeader == null || idempotencyKeyHeader.isBlank()) {
            return null;
        }
        String chave = idempotencyKeyHeader.trim();
        if (chave.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new BusinessRuleException(
                    "O cabeçalho Idempotency-Key deve ter no máximo " + MAX_IDEMPOTENCY_KEY_LENGTH + " caracteres.");
        }
        String escopo = (emailNormalizado != null ? emailNormalizado : "anonymous") + ":" + chave;
        return sha256Hex(escopo);
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponível na JVM.", e);
        }
    }

    @Transactional
    public AgendamentoModel cancelar(Long id) {
        return cancelar(id, null, true);
    }

    @Transactional
    public AgendamentoModel cancelar(Long id, String emailSolicitante, boolean isGestor) {
        AgendamentoModel agendamento = agendamentoRepository.findByIdWithLock(id)
                .orElseThrow(() -> new ResourceNotFoundException("Agendamento não encontrado com ID: " + id));
        inicializarRelacionamentos(agendamento);

        if (!isGestor) {
            ClienteModel cliente = agendamento.getCliente();
            String emailCliente = cliente != null
                    ? dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(cliente.getEmail())
                    : null;
            String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(emailSolicitante);
            if (emailCliente == null || emailNormalizado == null || !emailCliente.equals(emailNormalizado)) {
                throw new org.springframework.security.access.AccessDeniedException(
                        "Acesso negado: você só pode cancelar os seus próprios agendamentos.");
            }
        }

        if (agendamento.getStatus() == StatusAgendamento.CANCELADO) {
            throw new ConflictException("Este agendamento já se encontra cancelado.");
        }
        if (agendamento.getStatus() == StatusAgendamento.CONCLUIDO) {
            throw new ConflictException("Atendimentos já concluídos não podem ser cancelados.");
        }
        if (agendamento.getStatus() == StatusAgendamento.NAO_COMPARECEU) {
            throw new ConflictException("Agendamentos já registrados como não comparecimento (No-Show) não podem ser cancelados.");
        }

        LocalDateTime limiteCancelamento = agendamento.getDataHora().minusHours(1);
        if (agoraBrasilia().isAfter(limiteCancelamento)) {
            throw new BusinessRuleException("Agendamentos só podem ser cancelados com pelo menos 1 hora de antecedência.");
        }

        agendamento.setStatus(StatusAgendamento.CANCELADO);
        AgendamentoModel salvo = agendamentoRepository.save(agendamento);
        eventPublisher.publishEvent(criarEventoCancelamento(salvo));
        return salvo;
    }

    @Transactional
    public AgendamentoModel alterarHorarioPeloBarbeiroOuGestor(Long agendamentoId, String emailSolicitante, boolean isGestor, AlterarHorarioDTO dto) {
        // Ordem de locks canônica: BARBEIRO -> AGENDAMENTO (igual a agendar() e à desativação do barbeiro).
        // Travar o agendamento antes do barbeiro criava espera circular com uma criação/desativação
        // concorrente na mesma agenda (deadlock detectado pelo PostgreSQL ou timeout de 5s no lock).
        Long barbeiroId = agendamentoRepository.findBarbeiroIdById(agendamentoId)
                .orElseThrow(() -> new ResourceNotFoundException("Agendamento não encontrado com ID: " + agendamentoId));
        // Lock pessimista na agenda do barbeiro para evitar sobreposições concorrentes
        BarbeiroModel barbeiro = barbeiroService.buscarPorIdComLock(barbeiroId)
                .orElseThrow(() -> new ResourceNotFoundException("Barbeiro não encontrado com ID: " + barbeiroId));

        AgendamentoModel agendamento = agendamentoRepository.findByIdWithLock(agendamentoId)
                .orElseThrow(() -> new ResourceNotFoundException("Agendamento não encontrado com ID: " + agendamentoId));
        inicializarRelacionamentos(agendamento);
        if (agendamento.getBarbeiro() == null || !barbeiroId.equals(agendamento.getBarbeiro().getId())) {
            throw new ConflictException("O agendamento foi alterado por outra operação. Atualize a agenda e tente novamente.");
        }

        String emailBarbeiro = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(agendamento.getBarbeiro().getEmail());
        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(emailSolicitante);
        if (!isGestor && (emailBarbeiro == null || !emailBarbeiro.equals(emailNormalizado))) {
            throw new org.springframework.security.access.AccessDeniedException("Você só pode alterar agendamentos da sua própria agenda.");
        }

        if (agendamento.getStatus() != StatusAgendamento.AGENDADO) {
            throw new ConflictException("Apenas agendamentos com status AGENDADO podem ter o horário alterado.");
        }

        int duracao = agendamento.getDuracaoTotalMinutos() != null
                ? agendamento.getDuracaoTotalMinutos()
                : (agendamento.getServico() != null ? agendamento.getServico().getDuracaoMinutos() : 30);
        LocalDateTime novoInicio = dto.novaDataHora();
        LocalDateTime novoFim = novoInicio.plusMinutes(duracao);

        validarDentroDoExpedienteEPausa(barbeiro, novoInicio, novoFim);

        if (bloqueioAgendaRepository != null
                && bloqueioAgendaRepository.existsConflitoBloqueio(barbeiro.getId(), novoInicio, novoFim)) {
            throw new ConflictException("O barbeiro possui um bloqueio de agenda/folga registrado no novo horário selecionado.");
        }

        boolean conflito = agendamentoRepository.existsConflitoHorarioBarbeiroIgnorandoId(
                agendamento.getBarbeiro().getId(), novoInicio, novoFim, StatusAgendamento.AGENDADO, agendamento.getId());

        if (conflito) {
            throw new ConflictException("Conflito de horário na nova data selecionada para o barbeiro.");
        }

        String papel = isGestor ? "Gestor" : "Barbeiro";
        agendamento.setDataHora(novoInicio);
        agendamento.setDataHoraFim(novoFim);
        agendamento.setNotaAlteracao(truncarSeguro("Alterado pelo " + papel + ": " + dto.notaAlteracao().trim(), 500));

        return agendamentoRepository.save(agendamento);
    }

    @Transactional
    public AgendamentoModel cancelarPeloBarbeiroOuGestor(Long agendamentoId, String emailSolicitante, boolean isGestor, CancelarAgendamentoBarbeiroDTO dto) {
        AgendamentoModel agendamento = agendamentoRepository.findByIdWithLock(agendamentoId)
                .orElseThrow(() -> new ResourceNotFoundException("Agendamento não encontrado com ID: " + agendamentoId));
        inicializarRelacionamentos(agendamento);

        String emailBarbeiro = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(agendamento.getBarbeiro().getEmail());
        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(emailSolicitante);
        if (!isGestor && (emailBarbeiro == null || !emailBarbeiro.equals(emailNormalizado))) {
            throw new org.springframework.security.access.AccessDeniedException("Você só pode cancelar agendamentos da sua própria agenda.");
        }

        if (agendamento.getStatus() == StatusAgendamento.CANCELADO) {
            throw new ConflictException("Este agendamento já se encontra cancelado.");
        }
        if (agendamento.getStatus() == StatusAgendamento.CONCLUIDO) {
            throw new ConflictException("Atendimentos já concluídos não podem ser cancelados.");
        }
        if (agendamento.getStatus() == StatusAgendamento.NAO_COMPARECEU) {
            throw new ConflictException("Agendamentos já registrados como não comparecimento (No-Show) não podem ser cancelados.");
        }

        String papel = isGestor ? "Gestor" : "Barbeiro";
        agendamento.setStatus(StatusAgendamento.CANCELADO);
        agendamento.setNotaAlteracao(truncarSeguro("Cancelado pelo " + papel + ". Motivo: " + dto.motivo().trim(), 500));

        AgendamentoModel salvo = agendamentoRepository.save(agendamento);
        eventPublisher.publishEvent(criarEventoCancelamento(salvo));
        return salvo;
    }

    private AgendamentoCriadoEvent criarEventoCriacao(AgendamentoModel model) {
        return new AgendamentoCriadoEvent(
                model.getId(),
                model.getCliente() != null ? model.getCliente().getId() : null,
                model.getCliente() != null ? model.getCliente().getNome() : model.getNomeNaoUsuario(),
                model.getCliente() != null ? model.getCliente().getEmail() : null,
                model.getBarbeiro().getId(),
                model.getBarbeiro().getNome(),
                model.getServico() != null ? model.getServico().getNome() : null,
                model.getDataHora(),
                model.getDataHoraFim(),
                model.getPreco(),
                model.getCliente() == null
        );
    }

    private AgendamentoCanceladoEvent criarEventoCancelamento(AgendamentoModel model) {
        return new AgendamentoCanceladoEvent(
                model.getId(),
                model.getCliente() != null ? model.getCliente().getNome() : model.getNomeNaoUsuario(),
                model.getCliente() != null ? model.getCliente().getEmail() : null,
                model.getBarbeiro().getNome(),
                model.getDataHora(),
                model.getNotaAlteracao()
        );
    }

    /**
     * Registra ausência do cliente (No-Show): altera o status do agendamento para {@code NAO_COMPARECEU}
     * sem gerar faturamento nem comissão no histórico financeiro.
     */
    @Transactional
    public AgendamentoModel marcarNaoCompareceu(Long agendamentoId, String emailSolicitante, boolean isGestor, String observacao) {
        AgendamentoModel agendamento = agendamentoRepository.findByIdWithLock(agendamentoId)
                .orElseThrow(() -> new ResourceNotFoundException("Agendamento não encontrado com ID: " + agendamentoId));
        inicializarRelacionamentos(agendamento);

        String emailBarbeiro = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(agendamento.getBarbeiro().getEmail());
        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(emailSolicitante);
        if (!isGestor && (emailBarbeiro == null || !emailBarbeiro.equals(emailNormalizado))) {
            throw new org.springframework.security.access.AccessDeniedException("Você só pode registrar ausência em agendamentos da sua própria agenda.");
        }

        if (agendamento.getStatus() != StatusAgendamento.AGENDADO) {
            throw new ConflictException("Apenas agendamentos com status AGENDADO podem ser marcados como Não Compareceu (No-Show).");
        }

        String papel = isGestor ? "Gestor" : "Barbeiro";
        String detalhe = (observacao != null && !observacao.isBlank()) ? observacao.trim() : "Cliente não compareceu no horário agendado";
        agendamento.setStatus(StatusAgendamento.NAO_COMPARECEU);
        agendamento.setNotaAlteracao(truncarSeguro("No-Show registrado pelo " + papel + ": " + detalhe, 500));

        return agendamentoRepository.save(agendamento);
    }

    /**
     * Conclui um atendimento: marca o agendamento como CONCLUIDO e grava um snapshot imutável
     * em {@code atendimento_historico} com valor pago, forma de pagamento e comissão vigente.
     */
    @Transactional
    public AtendimentoHistoricoModel concluirAtendimento(Long agendamentoId, String emailSolicitante, boolean isGestor, ConcluirAtendimentoDTO dto) {
        AgendamentoModel agendamento = agendamentoRepository.findByIdWithLock(agendamentoId)
                .orElseThrow(() -> new ResourceNotFoundException("Agendamento não encontrado com ID: " + agendamentoId));

        BarbeiroModel barbeiro = agendamento.getBarbeiro();
        String emailBarbeiro = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(barbeiro.getEmail());
        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(emailSolicitante);
        if (!isGestor && (emailBarbeiro == null || !emailBarbeiro.equals(emailNormalizado))) {
            throw new org.springframework.security.access.AccessDeniedException("Você só pode concluir atendimentos da sua própria agenda.");
        }
        if (agendamento.getStatus() != StatusAgendamento.AGENDADO) {
            throw new ConflictException("Apenas agendamentos com status AGENDADO podem ser concluídos.");
        }
        LocalDateTime agoraBrasilia = agoraBrasilia();
        if (agendamento.getDataHora().isAfter(agoraBrasilia)) {
            throw new BusinessRuleException("Não é possível concluir um atendimento que ainda não começou.");
        }
        if (historicoRepository.existsByAgendamentoId(agendamentoId)) {
            throw new ConflictException("Este atendimento já foi registrado no histórico.");
        }

        ServicoModel servico = agendamento.getServico();
        BigDecimal valorTabela = agendamento.getPreco() != null
                ? agendamento.getPreco()
                : (servico != null ? servico.getPreco() : null);

        BigDecimal valorPago = dto.valorPago() != null ? dto.valorPago() : valorTabela;
        if (valorPago == null) {
            throw new BusinessRuleException("Informe o valor pago: este atendimento não possui preço de serviço associado.");
        }
        valorPago = valorPago.setScale(2, RoundingMode.HALF_UP);

        BigDecimal percentual = barbeiro.getPercentualComissao() != null
                ? barbeiro.getPercentualComissao()
                : BarbeiroModel.PERCENTUAL_COMISSAO_PADRAO;
        BigDecimal valorComissao = valorPago.multiply(percentual).divide(CEM, 2, RoundingMode.HALF_UP);

        ClienteModel cliente = agendamento.getCliente();
        // Serializa conclusões simultâneas do MESMO cliente (ex.: corte com Barbeiro A e barba com
        // Barbeiro B): sem o lock, ambas leem "9 concluídos" e concedem o prêmio da 10ª visita duas vezes.
        // Ordem fixa de locks (agendamento -> cliente) evita deadlock entre conclusões concorrentes.
        if (cliente != null && cliente.getId() != null) {
            clienteService.bloquearParaAtualizacao(cliente.getId());
        }
        FidelidadePolicy policy = fidelidadePolicy != null ? fidelidadePolicy : new FidelidadePolicy();
        long concluidosAnteriores = (cliente != null && cliente.getId() != null)
                ? historicoRepository.countByClienteId(cliente.getId())
                : 0L;
        boolean elegivelFidelidade = cliente != null && policy.isElegivelProximoDesconto(concluidosAnteriores, false);
        boolean descontoFidelidadeAplicado;
        if (dto.descontoFidelidadeAplicado() != null) {
            if (Boolean.TRUE.equals(dto.descontoFidelidadeAplicado()) && !elegivelFidelidade) {
                throw new BusinessRuleException(
                        "Este cliente não está elegível ao desconto de fidelidade neste atendimento.");
            }
            descontoFidelidadeAplicado = Boolean.TRUE.equals(dto.descontoFidelidadeAplicado());
        } else {
            descontoFidelidadeAplicado = elegivelFidelidade;
        }

        String nomeServicoSnapshot = truncarSeguro(
                (agendamento.getDescricaoServicos() != null && !agendamento.getDescricaoServicos().isBlank())
                        ? agendamento.getDescricaoServicos()
                        : (servico != null ? servico.getNome() : "Atendimento avulso"),
                500);

        AtendimentoHistoricoModel historico = AtendimentoHistoricoModel.builder()
                .agendamentoId(agendamento.getId())
                .barbeiroId(barbeiro.getId())
                .barbeiroNome(barbeiro.getNome())
                .servicoId(servico != null ? servico.getId() : null)
                .servicoNome(nomeServicoSnapshot)
                .clienteId(cliente != null ? cliente.getId() : null)
                .clienteNome(cliente != null ? cliente.getNome() : agendamento.getNomeNaoUsuario())
                .clienteNaoUsuario(cliente == null)
                .dataHoraAtendimento(agendamento.getDataHora())
                .dataHoraConclusao(agoraBrasilia)
                .valorTabela(valorTabela)
                .valorPago(valorPago)
                .formaPagamento(dto.formaPagamento())
                .percentualComissao(percentual)
                .valorComissao(valorComissao)
                .descontoFidelidadeAplicado(descontoFidelidadeAplicado)
                .concluidoPor(emailNormalizado != null ? emailNormalizado : emailSolicitante)
                .build();

        agendamento.setStatus(StatusAgendamento.CONCLUIDO);
        agendamentoRepository.save(agendamento);

        AtendimentoHistoricoModel historicoSalvo = historicoRepository.save(historico);

        // Desconto de fidelidade (valor pago MENOR que a tabela) é esperado: não é divergência de caixa.
        // Fidelidade com valor MAIOR que a tabela continua auditado.
        boolean descontoFidelidadeEsperado = descontoFidelidadeAplicado
                && valorTabela != null && valorPago.compareTo(valorTabela) < 0;
        if (valorTabela != null && valorPago.compareTo(valorTabela) != 0 && !descontoFidelidadeEsperado) {
            log.warn("[AUDITORIA CAIXA] Divergência de valor no fechamento: agendamentoId={}, barbeiroId={}, valorTabela={}, valorPago={}, descontoFidelidade={}, operador={}, isGestor={}",
                    agendamentoId,
                    barbeiro.getId(),
                    valorTabela,
                    valorPago,
                    descontoFidelidadeAplicado,
                    SecurityUtils.maskEmail(emailNormalizado != null ? emailNormalizado : emailSolicitante),
                    isGestor);
        }

        return historicoSalvo;
    }

    /**
     * Garante que proxies LAZY utilizados pelo AgendamentoMapper fora da transação (open-in-view=false)
     * estejam inicializados quando a entidade é carregada via findByIdWithLock (sem outer join).
     */
    private void inicializarRelacionamentos(AgendamentoModel agendamento) {
        if (agendamento.getBarbeiro() != null) {
            agendamento.getBarbeiro().getNome();
        }
        if (agendamento.getCliente() != null) {
            agendamento.getCliente().getNome();
        }
        if (agendamento.getServico() != null) {
            agendamento.getServico().getNome();
        }
    }

    private List<ServicoModel> carregarServicosAtivosEmLote(Set<Long> idsServicos) {
        Map<Long, ServicoModel> encontrados = servicoService.buscarPorIds(idsServicos).stream()
                .collect(Collectors.toMap(ServicoModel::getId, Function.identity(), (a, b) -> a));

        List<ServicoModel> ordenados = new ArrayList<>(idsServicos.size());
        for (Long sId : idsServicos) {
            ServicoModel servico = encontrados.get(sId);
            if (servico == null) {
                throw new ResourceNotFoundException("Serviço não encontrado com ID: " + sId);
            }
            if (Boolean.FALSE.equals(servico.getAtivo())) {
                throw new BusinessRuleException("Este serviço não está mais disponível: " + servico.getNome());
            }
            ordenados.add(servico);
        }
        return ordenados;
    }

    private String truncarSeguro(String valor, int maxLength) {
        if (valor == null || valor.length() <= maxLength) {
            return valor;
        }
        return valor.substring(0, maxLength);
    }

    @Transactional(readOnly = true)
    public List<LocalTime> calcularHorariosDisponiveis(Long barbeiroId, Long servicoId, LocalDate data) {
        List<Long> servicoIds = servicoId != null ? List.of(servicoId) : List.of();
        return calcularHorariosDisponiveis(barbeiroId, servicoIds, data);
    }

    @Transactional(readOnly = true)
    public List<LocalTime> calcularHorariosDisponiveis(Long barbeiroId, List<Long> servicoIds, LocalDate data) {
        if (barbeiroId == null || data == null) {
            throw new BusinessRuleException("Barbeiro e data são obrigatórios para consultar disponibilidade.");
        }

        BarbeiroModel barbeiro = barbeiroService.buscarPorId(barbeiroId)
                .filter(b -> Boolean.TRUE.equals(b.getAtivo()))
                .orElseThrow(() -> new ResourceNotFoundException("Barbeiro ativo não encontrado."));

        Set<Long> idsUnicos = extrairServicosUnicosLimitados(servicoIds, null);
        int duracaoMinutos = 30;
        if (!idsUnicos.isEmpty()) {
            List<ServicoModel> servicos = carregarServicosAtivosEmLote(idsUnicos);
            int soma = servicos.stream()
                    .mapToInt(s -> s.getDuracaoMinutos() != null && s.getDuracaoMinutos() > 0 ? s.getDuracaoMinutos() : 30)
                    .sum();
            if (soma > 0) {
                duracaoMinutos = soma;
            }
        }

        // Feriado, folga semanal ou horário personalizado do dia têm prioridade sobre o padrão do cadastro
        JornadaDia jornada = expedienteService.jornadaDo(barbeiro, data);
        if (!jornada.aberto()) {
            return new ArrayList<>();
        }
        LocalTime inicioExpediente = jornada.inicio();
        LocalTime fimExpediente = jornada.fim();

        LocalTime inicioPausa = jornada.pausaInicio();
        LocalTime fimPausa = jornada.pausaFim();

        LocalDateTime inicioDia = data.atStartOfDay();
        LocalDateTime fimDiaExclusivo = data.plusDays(1).atStartOfDay();

        List<AgendamentoModel> agendamentos = agendamentoRepository.findByBarbeiroIdAndPeriodoAndStatus(
                barbeiroId, inicioDia, fimDiaExclusivo, StatusAgendamento.AGENDADO);

        List<BloqueioAgendaModel> bloqueios = bloqueioAgendaRepository != null
                ? bloqueioAgendaRepository.findByBarbeiroIdNoPeriodo(barbeiroId, inicioDia, fimDiaExclusivo)
                : List.of();

        List<LocalTime> horariosLivres = new ArrayList<>();
        LocalDateTime slotInicio = data.atTime(inicioExpediente);
        LocalDateTime limiteExpediente = data.atTime(fimExpediente);
        if (!limiteExpediente.isAfter(slotInicio)) {
            return horariosLivres;
        }

        LocalDateTime pausaInicioDt = (inicioPausa != null && fimPausa != null) ? data.atTime(inicioPausa) : null;
        LocalDateTime pausaFimDt = (inicioPausa != null && fimPausa != null) ? data.atTime(fimPausa) : null;
        LocalDateTime agoraBrasilia = agoraBrasilia();

        while (!slotInicio.plusMinutes(duracaoMinutos).isAfter(limiteExpediente)) {
            final LocalDateTime inicioAtual = slotInicio;
            final LocalDateTime slotFim = inicioAtual.plusMinutes(duracaoMinutos);

            boolean noPassado = inicioAtual.isBefore(agoraBrasilia);

            boolean emHorarioDePausa = pausaInicioDt != null
                    && inicioAtual.isBefore(pausaFimDt)
                    && slotFim.isAfter(pausaInicioDt);

            boolean emBloqueio = bloqueios.stream().anyMatch(b ->
                    inicioAtual.isBefore(b.getDataHoraFim()) && slotFim.isAfter(b.getDataHoraInicio()));

            boolean ocupado = agendamentos.stream().anyMatch(a -> {
                LocalDateTime aInicio = a.getDataHora();
                LocalDateTime aFim = a.getDataHoraFim() != null ? a.getDataHoraFim() : a.getDataHora().plusMinutes(30);
                return inicioAtual.isBefore(aFim) && slotFim.isAfter(aInicio);
            });

            if (!noPassado && !emHorarioDePausa && !emBloqueio && !ocupado) {
                horariosLivres.add(inicioAtual.toLocalTime());
            }

            slotInicio = slotInicio.plusMinutes(30);
        }

        return horariosLivres;
    }

    private Set<Long> extrairServicosUnicosLimitados(List<Long> servicoIds, Long servicoIdUnico) {
        if (servicoIds != null && servicoIds.size() > MAX_IDS_BRUTOS_REQUISICAO) {
            throw new BusinessRuleException(
                    "Quantidade máxima de parâmetros de serviço excedida (máx. " + MAX_IDS_BRUTOS_REQUISICAO + ").");
        }
        Set<Long> idsUnicos = new LinkedHashSet<>();
        if (servicoIds != null) {
            servicoIds.stream().filter(Objects::nonNull).forEach(idsUnicos::add);
        }
        if (servicoIdUnico != null) {
            idsUnicos.add(servicoIdUnico);
        }
        if (idsUnicos.size() > MAX_SERVICOS_POR_AGENDAMENTO) {
            throw new BusinessRuleException(
                    "É permitido selecionar no máximo " + MAX_SERVICOS_POR_AGENDAMENTO + " serviços distintos por agendamento.");
        }
        return idsUnicos;
    }

    private void validarDentroDoExpedienteEPausa(BarbeiroModel barbeiro, LocalDateTime inicio, LocalDateTime fim) {
        // Feriado > expediente semanal personalizado > horário padrão do cadastro
        JornadaDia jornada = expedienteService.jornadaDo(barbeiro, inicio.toLocalDate());
        if (!jornada.aberto()) {
            throw new BusinessRuleException(jornada.motivoFechado());
        }
        LocalTime inicioExpediente = jornada.inicio();
        LocalTime fimExpediente = jornada.fim();

        LocalTime inicioSlot = inicio.toLocalTime();
        LocalTime fimSlot = fim.toLocalTime();
        boolean cruzouDia = !fim.toLocalDate().equals(inicio.toLocalDate());

        if (cruzouDia || fimSlot.isBefore(inicioSlot) || inicioSlot.isBefore(inicioExpediente) || fimSlot.isAfter(fimExpediente)) {
            throw new BusinessRuleException(String.format(
                    "O horário solicitado (%s às %s) está fora do expediente do barbeiro (%s às %s).",
                    inicioSlot, fimSlot, inicioExpediente, fimExpediente));
        }

        if (jornada.temPausa()) {
            LocalTime inicioPausa = jornada.pausaInicio();
            LocalTime fimPausa = jornada.pausaFim();
            if (inicioSlot.isBefore(fimPausa) && fimSlot.isAfter(inicioPausa)) {
                throw new BusinessRuleException(String.format(
                        "O horário solicitado (%s às %s) conflita com o intervalo de pausa/almoço do barbeiro (%s às %s).",
                        inicioSlot, fimSlot, inicioPausa, fimPausa));
            }
        }
    }
}
