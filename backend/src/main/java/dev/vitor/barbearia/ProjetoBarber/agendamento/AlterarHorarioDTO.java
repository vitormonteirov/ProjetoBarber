package dev.vitor.barbearia.ProjetoBarber.agendamento;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public record AlterarHorarioDTO(
    @NotNull(message = "A nova data e hora são obrigatórias.")
    @Future(message = "O novo horário deve ser futuro.")
    LocalDateTime novaDataHora,

    @NotBlank(message = "A nota de alteração é obrigatória para rastreabilidade com o cliente.")
    @Size(max = 400, message = "A nota de alteração deve ter no máximo 400 caracteres.")
    String notaAlteracao
) {}
