package dev.vitor.barbearia.ProjetoBarber.notificacao;

import java.time.LocalDateTime;

/**
 * Agendamento cancelado automaticamente (ex.: desativação de barbeiro/cliente) cujo cliente precisa
 * ser avisado pela barbearia. Fica em {@code notificacao/} (pacote folha) para ser compartilhado por
 * {@code barbeiro/}, {@code cliente/} e {@code agendamento/} sem criar dependência cíclica.
 */
public record AgendamentoCanceladoResumo(
        Long agendamentoId,
        LocalDateTime dataHora,
        String barbeiroNome,
        String clienteNome,
        String clienteTelefone
) {
}
