package dev.vitor.barbearia.ProjetoBarber.agendamento;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelarAgendamentoBarbeiroDTO(
    @NotBlank(message = "A nota de alteração/motivo do cancelamento é obrigatória.")
    @Size(max = 400, message = "O motivo do cancelamento deve ter no máximo 400 caracteres.")
    String motivo
) {}
