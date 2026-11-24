package dev.vitor.barbearia.ProjetoBarber.agendamento;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public record AgendamentoDTO(
    @Positive(message = "O ID do cliente deve ser positivo.") Long clienteId,
    @NotNull(message = "O ID do barbeiro é obrigatório.") @Positive(message = "O ID do barbeiro deve ser positivo.") Long barbeiroId,
    @Positive(message = "O ID do serviço deve ser positivo.") Long servicoId,
    @Size(max = 10, message = "Selecione no máximo 10 serviços por agendamento.")
    List<@NotNull(message = "O ID do serviço na lista não pode ser nulo.") @Positive(message = "O ID do serviço deve ser positivo.") Long> servicoIds,
    @NotNull(message = "A data e hora do agendamento são obrigatórias.")
    @Future(message = "O agendamento deve ser para um horário no futuro.") LocalDateTime dataHora,
    @Size(max = 120, message = "O nome do cliente avulso deve ter no máximo 120 caracteres.") String nomeNaoUsuario,
    @Size(max = 20, message = "O telefone do cliente avulso deve ter no máximo 20 caracteres.") String telefoneNaoUsuario
) {
    public AgendamentoDTO(
            Long clienteId,
            Long barbeiroId,
            Long servicoId,
            LocalDateTime dataHora,
            String nomeNaoUsuario,
            String telefoneNaoUsuario) {
        this(clienteId, barbeiroId, servicoId, null, dataHora, nomeNaoUsuario, telefoneNaoUsuario);
    }

    public AgendamentoDTO(Long clienteId, Long barbeiroId, LocalDateTime dataHora) {
        this(clienteId, barbeiroId, null, null, dataHora, null, null);
    }

    public AgendamentoDTO(Long clienteId, Long barbeiroId, Long servicoId, LocalDateTime dataHora) {
        this(clienteId, barbeiroId, servicoId, null, dataHora, null, null);
    }
}
