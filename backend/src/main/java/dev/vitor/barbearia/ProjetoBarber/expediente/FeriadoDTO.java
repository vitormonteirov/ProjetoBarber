package dev.vitor.barbearia.ProjetoBarber.expediente;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record FeriadoDTO(
        @NotNull(message = "A data do feriado é obrigatória.")
        LocalDate data,

        @NotBlank(message = "A descrição do feriado é obrigatória.")
        @Size(max = 120, message = "A descrição deve ter no máximo 120 caracteres.")
        String descricao
) {}
