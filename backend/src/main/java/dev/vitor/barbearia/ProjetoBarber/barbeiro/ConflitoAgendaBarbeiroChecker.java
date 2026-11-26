package dev.vitor.barbearia.ProjetoBarber.barbeiro;

import java.time.LocalDateTime;

/**
 * Porta de inversão de dependência para verificar conflitos com agendamentos ativos sem criar
 * dependência cíclica do pacote {@code barbeiro} para {@code agendamento}.
 */
public interface ConflitoAgendaBarbeiroChecker {

    boolean existeAgendamentoAtivoNoIntervalo(Long barbeiroId, LocalDateTime inicio, LocalDateTime fim);
}
