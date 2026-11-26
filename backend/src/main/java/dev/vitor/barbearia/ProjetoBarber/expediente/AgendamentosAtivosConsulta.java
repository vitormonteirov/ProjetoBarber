package dev.vitor.barbearia.ProjetoBarber.expediente;

import java.time.LocalDateTime;

/**
 * Porta de inversão de dependência: permite ao {@code expediente} saber quantos agendamentos ativos
 * existem num intervalo (ex.: impacto de um feriado) sem importar o pacote {@code agendamento}
 * — que já depende de {@code expediente} —, mantendo o grafo de pacotes acíclico.
 * A implementação vive em {@code agendamento/}.
 */
public interface AgendamentosAtivosConsulta {

    /** Agendamentos com status AGENDADO no intervalo semiaberto [inicio, fimExclusivo). */
    long contarAgendadosNoPeriodo(LocalDateTime inicio, LocalDateTime fimExclusivo);
}
