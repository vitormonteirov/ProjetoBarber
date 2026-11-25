package dev.vitor.barbearia.ProjetoBarber.expediente;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Grade semanal completa (até 7 dias). Dias omitidos voltam a usar o horário padrão do barbeiro. */
public record ExpedienteSemanalDTO(
        @NotNull(message = "Informe a lista de dias.")
        @Size(max = 7, message = "A grade semanal tem no máximo 7 dias.")
        List<@Valid @NotNull ExpedienteDiaDTO> dias
) {}
