package dev.vitor.barbearia.ProjetoBarber.agendamento;

import dev.vitor.barbearia.ProjetoBarber.fidelidade.FidelidadePolicy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class AgendamentoMapper {

    private final FidelidadePolicy fidelidadePolicy;

    public AgendamentoMapper() {
        this(new FidelidadePolicy());
    }

    @Autowired
    public AgendamentoMapper(FidelidadePolicy fidelidadePolicy) {
        this.fidelidadePolicy = fidelidadePolicy != null ? fidelidadePolicy : new FidelidadePolicy();
    }

    public AgendamentoResponseDTO toResponseDTO(AgendamentoModel model) {
        return toResponseDTO(model, 0L, 0L);
    }

    public AgendamentoResponseDTO toResponseDTO(AgendamentoModel model, long totalConcluidos, long faltasCount) {
        if (model == null) return null;
        boolean isNaoUsuario = model.getCliente() == null;
        String clienteNomeExibicao = isNaoUsuario
                ? (model.getNomeNaoUsuario() != null ? model.getNomeNaoUsuario() + " (Não Cadastrado)" : "Cliente Avulso (Não Cadastrado)")
                : model.getCliente().getNome();

        String clienteTelefone = isNaoUsuario
                ? model.getTelefoneNaoUsuario()
                : (model.getCliente() != null ? model.getCliente().getTelefone() : null);

        String servicoNomeExibicao = (model.getDescricaoServicos() != null && !model.getDescricaoServicos().isBlank())
                ? model.getDescricaoServicos()
                : (model.getServico() != null ? model.getServico().getNome() : null);

        Integer duracaoTotal = model.getDuracaoTotalMinutos() != null
                ? model.getDuracaoTotalMinutos()
                : (model.getServico() != null ? model.getServico().getDuracaoMinutos() : 30);

        boolean elegivelFidelidade = fidelidadePolicy.isElegivelProximoDesconto(totalConcluidos, isNaoUsuario);

        return new AgendamentoResponseDTO(
            model.getId(),
            model.getCliente() != null ? model.getCliente().getId() : null,
            clienteNomeExibicao,
            clienteTelefone,
            model.getBarbeiro() != null ? model.getBarbeiro().getId() : null,
            model.getBarbeiro() != null ? model.getBarbeiro().getNome() : null,
            model.getServico() != null ? model.getServico().getId() : null,
            servicoNomeExibicao,
            duracaoTotal,
            model.getDataHora(),
            model.getDataHoraFim(),
            model.getPreco(),
            model.getStatus() != null ? model.getStatus().name() : null,
            model.getNotaAlteracao(),
            isNaoUsuario,
            model.getNomeNaoUsuario(),
            model.getTelefoneNaoUsuario(),
            isNaoUsuario ? 0L : totalConcluidos,
            isNaoUsuario ? 0L : faltasCount,
            elegivelFidelidade
        );
    }

    public Page<AgendamentoResponseDTO> toResponseDTOPage(
            Page<AgendamentoModel> page,
            Map<Long, Long> concluidosPorCliente,
            Map<Long, Long> faltasPorCliente) {
        return page.map(model -> {
            Long clienteId = model.getCliente() != null ? model.getCliente().getId() : null;
            if (clienteId == null) {
                return toResponseDTO(model, 0L, 0L);
            }
            long concluidos = concluidosPorCliente != null ? concluidosPorCliente.getOrDefault(clienteId, 0L) : 0L;
            long faltas = faltasPorCliente != null ? faltasPorCliente.getOrDefault(clienteId, 0L) : 0L;
            return toResponseDTO(model, concluidos, faltas);
        });
    }
}
