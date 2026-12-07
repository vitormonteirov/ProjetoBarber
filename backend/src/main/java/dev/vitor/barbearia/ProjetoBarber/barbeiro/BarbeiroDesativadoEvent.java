package dev.vitor.barbearia.ProjetoBarber.barbeiro;

import dev.vitor.barbearia.ProjetoBarber.notificacao.AgendamentoCanceladoResumo;

import java.util.ArrayList;
import java.util.List;

/**
 * Evento de domínio publicado na mesma transação quando um barbeiro é desativado,
 * permitindo cancelar automaticamente agendamentos futuros pendentes sem acoplar
 * o pacote {@code barbeiro} ao pacote {@code agendamento}.
 *
 * <p>{@code cancelados} é preenchida pelo listener (execução síncrona) com os agendamentos cancelados,
 * para que o serviço devolva ao Gestor a lista de clientes a avisar.</p>
 */
public record BarbeiroDesativadoEvent(Long barbeiroId, String nome, List<AgendamentoCanceladoResumo> cancelados) {

    public BarbeiroDesativadoEvent(Long barbeiroId, String nome) {
        this(barbeiroId, nome, new ArrayList<>());
    }
}
