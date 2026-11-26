package dev.vitor.barbearia.ProjetoBarber.agendamento;

import dev.vitor.barbearia.ProjetoBarber.expediente.AgendamentosAtivosConsulta;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class AgendamentosAtivosConsultaImpl implements AgendamentosAtivosConsulta {

    private final AgendamentoRepository agendamentoRepository;

    @Override
    public long contarAgendadosNoPeriodo(LocalDateTime inicio, LocalDateTime fimExclusivo) {
        return agendamentoRepository.countPorPeriodoEStatus(inicio, fimExclusivo, StatusAgendamento.AGENDADO);
    }
}
