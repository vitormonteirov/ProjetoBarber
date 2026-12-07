package dev.vitor.barbearia.ProjetoBarber.agendamento;

import dev.vitor.barbearia.ProjetoBarber.barbeiro.ConflitoAgendaBarbeiroChecker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class ConflitoAgendaBarbeiroCheckerImpl implements ConflitoAgendaBarbeiroChecker {

    private final AgendamentoRepository agendamentoRepository;

    @Override
    public boolean existeAgendamentoAtivoNoIntervalo(Long barbeiroId, LocalDateTime inicio, LocalDateTime fim) {
        return agendamentoRepository.existsConflitoHorarioBarbeiro(
                barbeiroId, inicio, fim, StatusAgendamento.AGENDADO);
    }
}
