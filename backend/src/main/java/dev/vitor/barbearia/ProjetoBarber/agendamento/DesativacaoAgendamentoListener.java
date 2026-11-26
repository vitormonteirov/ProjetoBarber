package dev.vitor.barbearia.ProjetoBarber.agendamento;

import dev.vitor.barbearia.ProjetoBarber.config.TimeConfig;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroDesativadoEvent;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteDesativadoEvent;
import dev.vitor.barbearia.ProjetoBarber.notificacao.AgendamentoCanceladoResumo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Cancela automaticamente agendamentos futuros em aberto ({@code AGENDADO}) quando um barbeiro
 * ou cliente é desativado, evitando agendamentos órfãos na agenda. Executa sincronamente
 * dentro da mesma transação de desativação.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DesativacaoAgendamentoListener {

    static final String NOTA_BARBEIRO_DESATIVADO =
            "Cancelado automaticamente: profissional desativado pela barbearia.";
    static final String NOTA_CLIENTE_DESATIVADO =
            "Cancelado automaticamente: cadastro de cliente desativado.";

    private final AgendamentoRepository agendamentoRepository;
    private final Clock clock;

    @EventListener
    public void onBarbeiroDesativado(BarbeiroDesativadoEvent event) {
        if (event == null || event.barbeiroId() == null) {
            return;
        }
        LocalDateTime agora = LocalDateTime.now(clock != null ? clock : Clock.system(TimeConfig.ZONE_BRASILIA));
        List<AgendamentoModel> futuros = agendamentoRepository.findByBarbeiroIdAndStatusAndDataHoraAfter(
                event.barbeiroId(), StatusAgendamento.AGENDADO, agora);
        if (futuros.isEmpty()) {
            return;
        }
        for (AgendamentoModel agendamento : futuros) {
            agendamento.setStatus(StatusAgendamento.CANCELADO);
            agendamento.setNotaAlteracao(NOTA_BARBEIRO_DESATIVADO);
        }
        agendamentoRepository.saveAll(futuros);
        futuros.forEach(a -> event.cancelados().add(resumir(a)));
        log.info("[AGENDA] {} agendamento(s) futuro(s) cancelado(s) pela desativação do barbeiro id={}.",
                futuros.size(), event.barbeiroId());
    }

    @EventListener
    public void onClienteDesativado(ClienteDesativadoEvent event) {
        if (event == null || event.clienteId() == null) {
            return;
        }
        LocalDateTime agora = LocalDateTime.now(clock != null ? clock : Clock.system(TimeConfig.ZONE_BRASILIA));
        List<AgendamentoModel> futuros = agendamentoRepository.findByClienteIdAndStatusAndDataHoraAfter(
                event.clienteId(), StatusAgendamento.AGENDADO, agora);
        if (futuros.isEmpty()) {
            return;
        }
        for (AgendamentoModel agendamento : futuros) {
            agendamento.setStatus(StatusAgendamento.CANCELADO);
            agendamento.setNotaAlteracao(NOTA_CLIENTE_DESATIVADO);
        }
        agendamentoRepository.saveAll(futuros);
        futuros.forEach(a -> event.cancelados().add(resumir(a)));
        log.info("[AGENDA] {} agendamento(s) futuro(s) cancelado(s) pela desativação do cliente id={}.",
                futuros.size(), event.clienteId());
    }

    /** Resumo para o Gestor avisar o cliente (cadastrado ou avulso de balcão). Executa dentro da transação. */
    private static AgendamentoCanceladoResumo resumir(AgendamentoModel a) {
        boolean cadastrado = a.getCliente() != null;
        return new AgendamentoCanceladoResumo(
                a.getId(),
                a.getDataHora(),
                a.getBarbeiro() != null ? a.getBarbeiro().getNome() : null,
                cadastrado ? a.getCliente().getNome() : a.getNomeNaoUsuario(),
                cadastrado ? a.getCliente().getTelefone() : a.getTelefoneNaoUsuario());
    }
}
