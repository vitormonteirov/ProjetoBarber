package dev.vitor.barbearia.ProjetoBarber.expediente;

import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoRepository;
import dev.vitor.barbearia.ProjetoBarber.agendamento.StatusAgendamento;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroModel;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroRepository;
import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ConflictException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Fonte única da verdade sobre "quando um barbeiro atende". Combina, nesta ordem de prioridade:
 * <ol>
 *     <li>Feriados (barbearia inteira fechada);</li>
 *     <li>Expediente semanal personalizado do barbeiro (folga fixa ou horário diferente no dia);</li>
 *     <li>Horário padrão do cadastro do barbeiro.</li>
 * </ol>
 * Bloqueios pontuais (folga de um dia específico, consulta médica etc.) continuam em
 * {@code BloqueioAgendaService} e são aplicados por cima desta jornada.
 */
@Service
@RequiredArgsConstructor
public class ExpedienteService {

    private static final Locale PT_BR = Locale.of("pt", "BR");
    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Set<DayOfWeek> DIAS_FECHADOS_POR_PADRAO = Set.of(DayOfWeek.SUNDAY);

    private final ExpedienteDiaRepository expedienteDiaRepository;
    private final FeriadoRepository feriadoRepository;
    private final BarbeiroRepository barbeiroRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final Clock clock;

    // ---------------------------------------------------------------------------------------------
    // Resolução da jornada (usada pelo agendamento e pela disponibilidade)
    // ---------------------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public JornadaDia jornadaDo(BarbeiroModel barbeiro, LocalDate data) {
        var feriado = feriadoRepository.findByData(data);
        if (feriado.isPresent()) {
            return JornadaDia.fechado(String.format(
                    "A barbearia não abre em %s (%s).", data.format(DATA_BR), feriado.get().getDescricao()));
        }

        short diaSemana = (short) data.getDayOfWeek().getValue();
        Optional<ExpedienteDiaModel> personalizado = barbeiro.getId() != null
                ? expedienteDiaRepository.findByBarbeiroIdAndDiaSemana(barbeiro.getId(), diaSemana)
                : Optional.empty();

        if (personalizado.isPresent()) {
            ExpedienteDiaModel dia = personalizado.get();
            if (!Boolean.TRUE.equals(dia.getTrabalha())) {
                return JornadaDia.fechado(String.format(
                        "%s não atende neste dia da semana (%s).", barbeiro.getNome(), nomeDia(data.getDayOfWeek())));
            }
            return JornadaDia.aberto(dia.getHorarioInicio(), dia.getHorarioFim(), dia.getPausaInicio(), dia.getPausaFim());
        }

        if (fechadoPorPadrao(data.getDayOfWeek())) {
            return JornadaDia.fechado(String.format(
                    "A barbearia não abre aos %ss.", nomeDia(data.getDayOfWeek())));
        }

        return JornadaDia.aberto(
                barbeiro.getHorarioInicioExpediente() != null ? barbeiro.getHorarioInicioExpediente() : BarbeiroModel.EXPEDIENTE_INICIO_PADRAO,
                barbeiro.getHorarioFimExpediente() != null ? barbeiro.getHorarioFimExpediente() : BarbeiroModel.EXPEDIENTE_FIM_PADRAO,
                barbeiro.getHorarioInicioPausa(),
                barbeiro.getHorarioFimPausa());
    }

    // ---------------------------------------------------------------------------------------------
    // Grade semanal (Gestor)
    // ---------------------------------------------------------------------------------------------

    /** Sempre retorna os 7 dias (segunda a domingo), indicando quais estão personalizados. */
    @Transactional(readOnly = true)
    public List<ExpedienteDiaResponseDTO> obterGradeSemanal(Long barbeiroId) {
        BarbeiroModel barbeiro = buscarBarbeiro(barbeiroId);
        Map<Short, ExpedienteDiaModel> personalizados = expedienteDiaRepository
                .findByBarbeiroIdOrderByDiaSemanaAsc(barbeiroId).stream()
                .collect(Collectors.toMap(ExpedienteDiaModel::getDiaSemana, Function.identity()));

        List<ExpedienteDiaResponseDTO> grade = new ArrayList<>(7);
        for (DayOfWeek dow : DayOfWeek.values()) {
            ExpedienteDiaModel dia = personalizados.get((short) dow.getValue());
            if (dia != null) {
                grade.add(new ExpedienteDiaResponseDTO(dow.getValue(), nomeDia(dow), Boolean.TRUE.equals(dia.getTrabalha()),
                        dia.getHorarioInicio(), dia.getHorarioFim(), dia.getPausaInicio(), dia.getPausaFim(), true));
            } else if (fechadoPorPadrao(dow)) {
                grade.add(new ExpedienteDiaResponseDTO(dow.getValue(), nomeDia(dow), false,
                        null, null, null, null, false));
            } else {
                grade.add(new ExpedienteDiaResponseDTO(dow.getValue(), nomeDia(dow), true,
                        barbeiro.getHorarioInicioExpediente() != null ? barbeiro.getHorarioInicioExpediente() : BarbeiroModel.EXPEDIENTE_INICIO_PADRAO,
                        barbeiro.getHorarioFimExpediente() != null ? barbeiro.getHorarioFimExpediente() : BarbeiroModel.EXPEDIENTE_FIM_PADRAO,
                        barbeiro.getHorarioInicioPausa(), barbeiro.getHorarioFimPausa(), false));
            }
        }
        return grade;
    }

    /**
     * Substitui a grade semanal do barbeiro. Dias ausentes da lista voltam a usar o horário padrão
     * do cadastro. Agendamentos já marcados NÃO são cancelados automaticamente.
     */
    @Transactional
    public List<ExpedienteDiaResponseDTO> salvarGradeSemanal(Long barbeiroId, ExpedienteSemanalDTO dto) {
        buscarBarbeiro(barbeiroId);

        Set<Integer> diasVistos = new HashSet<>();
        List<ExpedienteDiaModel> novos = new ArrayList<>();
        for (ExpedienteDiaDTO dia : dto.dias()) {
            if (!diasVistos.add(dia.diaSemana())) {
                throw new BusinessRuleException("O dia da semana " + dia.diaSemana() + " foi informado mais de uma vez.");
            }
            novos.add(validarEConverter(barbeiroId, dia));
        }

        expedienteDiaRepository.deleteByBarbeiroId(barbeiroId);
        expedienteDiaRepository.flush();
        expedienteDiaRepository.saveAll(novos);
        return obterGradeSemanal(barbeiroId);
    }

    private ExpedienteDiaModel validarEConverter(Long barbeiroId, ExpedienteDiaDTO dia) {
        String nome = nomeDia(DayOfWeek.of(dia.diaSemana()));
        ExpedienteDiaModel.ExpedienteDiaModelBuilder model = ExpedienteDiaModel.builder()
                .barbeiroId(barbeiroId)
                .diaSemana(dia.diaSemana().shortValue())
                .trabalha(dia.trabalha());

        if (!Boolean.TRUE.equals(dia.trabalha())) {
            return model.build();
        }

        LocalTime inicio = dia.horarioInicio();
        LocalTime fim = dia.horarioFim();
        if (inicio == null || fim == null) {
            throw new BusinessRuleException("Informe o horário de início e de fim do expediente de " + nome + ".");
        }
        if (!fim.isAfter(inicio)) {
            throw new BusinessRuleException("Em " + nome + ", o fim do expediente deve ser depois do início.");
        }

        LocalTime pausaInicio = dia.pausaInicio();
        LocalTime pausaFim = dia.pausaFim();
        if ((pausaInicio == null) != (pausaFim == null)) {
            throw new BusinessRuleException("Em " + nome + ", informe o início e o fim da pausa (ou deixe ambos vazios).");
        }
        if (pausaInicio != null) {
            if (!pausaFim.isAfter(pausaInicio)) {
                throw new BusinessRuleException("Em " + nome + ", o fim da pausa deve ser depois do início.");
            }
            if (pausaInicio.isBefore(inicio) || pausaFim.isAfter(fim)) {
                throw new BusinessRuleException("Em " + nome + ", a pausa precisa estar dentro do expediente.");
            }
        }
        return model.horarioInicio(inicio).horarioFim(fim).pausaInicio(pausaInicio).pausaFim(pausaFim).build();
    }

    // ---------------------------------------------------------------------------------------------
    // Feriados (Gestor)
    // ---------------------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<FeriadoResponseDTO> listarFeriados(LocalDate desde) {
        LocalDate inicio = desde != null ? desde : LocalDate.now(clock);
        return feriadoRepository.findByDataGreaterThanEqualOrderByDataAsc(inicio).stream()
                .map(f -> FeriadoResponseDTO.of(f, null))
                .toList();
    }

    /**
     * Cadastra um feriado. Retorna também quantos agendamentos ativos já existem nesse dia, para que
     * o Gestor possa avisar/remarcar os clientes (eles não são cancelados automaticamente).
     */
    @Transactional
    public FeriadoResponseDTO criarFeriado(FeriadoDTO dto) {
        if (feriadoRepository.existsByData(dto.data())) {
            throw new ConflictException("Já existe um feriado cadastrado em " + dto.data().format(DATA_BR) + ".");
        }
        FeriadoModel salvo = feriadoRepository.save(FeriadoModel.builder()
                .data(dto.data())
                .descricao(dto.descricao().trim())
                .build());
        long afetados = agendamentoRepository.countPorPeriodoEStatus(
                dto.data().atStartOfDay(), dto.data().plusDays(1).atStartOfDay(), StatusAgendamento.AGENDADO);
        return FeriadoResponseDTO.of(salvo, afetados);
    }

    @Transactional
    public void removerFeriado(Long id) {
        if (!feriadoRepository.existsById(id)) {
            throw new ResourceNotFoundException("Feriado não encontrado com ID: " + id);
        }
        feriadoRepository.deleteById(id);
    }

    // ---------------------------------------------------------------------------------------------

    private BarbeiroModel buscarBarbeiro(Long barbeiroId) {
        return barbeiroRepository.findById(barbeiroId)
                .orElseThrow(() -> new ResourceNotFoundException("Barbeiro não encontrado com ID: " + barbeiroId));
    }

    /**
     * Dias em que a barbearia fecha quando o barbeiro não tem grade semanal personalizada para eles.
     * O Gestor ainda pode abrir um desses dias para um barbeiro específico na aba "Horários e Feriados".
     */
    static boolean fechadoPorPadrao(DayOfWeek dow) {
        return DIAS_FECHADOS_POR_PADRAO.contains(dow);
    }

    static String nomeDia(DayOfWeek dow) {
        return dow.getDisplayName(TextStyle.FULL, PT_BR);
    }
}
