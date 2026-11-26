package dev.vitor.barbearia.ProjetoBarber.cliente;

import dev.vitor.barbearia.ProjetoBarber.notificacao.AgendamentoCanceladoResumo;

import java.util.ArrayList;
import java.util.List;

/**
 * Evento de domínio publicado na mesma transação quando um cliente é desativado pelo gestor,
 * permitindo cancelar automaticamente agendamentos futuros pendentes sem acoplar
 * o pacote {@code cliente} ao pacote {@code agendamento}.
 *
 * <p>{@code cancelados} é preenchida pelo listener (execução síncrona) com os agendamentos cancelados.</p>
 */
public record ClienteDesativadoEvent(Long clienteId, String nome, List<AgendamentoCanceladoResumo> cancelados) {

    public ClienteDesativadoEvent(Long clienteId, String nome) {
        this(clienteId, nome, new ArrayList<>());
    }
}
