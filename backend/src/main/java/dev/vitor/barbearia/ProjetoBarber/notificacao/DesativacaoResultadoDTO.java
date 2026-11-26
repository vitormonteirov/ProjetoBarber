package dev.vitor.barbearia.ProjetoBarber.notificacao;

import java.util.List;

/**
 * Resposta da desativação de barbeiro/cliente: lista os agendamentos futuros cancelados em cascata
 * para que o Gestor avise cada cliente (a barbearia não envia notificação automática).
 */
public record DesativacaoResultadoDTO(int agendamentosCancelados, List<AgendamentoCanceladoResumo> agendamentos) {

    public static DesativacaoResultadoDTO de(List<AgendamentoCanceladoResumo> agendamentos) {
        List<AgendamentoCanceladoResumo> copia = agendamentos != null ? List.copyOf(agendamentos) : List.of();
        return new DesativacaoResultadoDTO(copia.size(), copia);
    }
}
