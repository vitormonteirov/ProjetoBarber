package dev.vitor.barbearia.ProjetoBarber.agendamento.event;

import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
public class AgendamentoCriadoEvent {
    private final Long agendamentoId;
    private final Long clienteId;
    private final String clienteNome;
    private final String clienteEmail;
    private final Long barbeiroId;
    private final String barbeiroNome;
    private final String servicoNome;
    private final LocalDateTime dataHora;
    private final LocalDateTime dataHoraFim;
    private final BigDecimal preco;
    private final boolean naoUsuario;

    public AgendamentoCriadoEvent(
            Long agendamentoId,
            Long clienteId,
            String clienteNome,
            String clienteEmail,
            Long barbeiroId,
            String barbeiroNome,
            String servicoNome,
            LocalDateTime dataHora,
            LocalDateTime dataHoraFim,
            BigDecimal preco,
            boolean naoUsuario) {
        this.agendamentoId = agendamentoId;
        this.clienteId = clienteId;
        this.clienteNome = clienteNome;
        this.clienteEmail = clienteEmail;
        this.barbeiroId = barbeiroId;
        this.barbeiroNome = barbeiroNome;
        this.servicoNome = servicoNome;
        this.dataHora = dataHora;
        this.dataHoraFim = dataHoraFim;
        this.preco = preco;
        this.naoUsuario = naoUsuario;
    }
}
