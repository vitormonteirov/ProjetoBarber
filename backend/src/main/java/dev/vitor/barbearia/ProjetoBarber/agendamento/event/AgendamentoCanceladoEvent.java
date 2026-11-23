package dev.vitor.barbearia.ProjetoBarber.agendamento.event;

import lombok.Getter;

import java.time.LocalDateTime;

@Getter
public class AgendamentoCanceladoEvent {
    private final Long agendamentoId;
    private final String clienteNome;
    private final String clienteEmail;
    private final String barbeiroNome;
    private final LocalDateTime dataHora;
    private final String notaAlteracao;

    public AgendamentoCanceladoEvent(
            Long agendamentoId,
            String clienteNome,
            String clienteEmail,
            String barbeiroNome,
            LocalDateTime dataHora,
            String notaAlteracao) {
        this.agendamentoId = agendamentoId;
        this.clienteNome = clienteNome;
        this.clienteEmail = clienteEmail;
        this.barbeiroNome = barbeiroNome;
        this.dataHora = dataHora;
        this.notaAlteracao = notaAlteracao;
    }
}
