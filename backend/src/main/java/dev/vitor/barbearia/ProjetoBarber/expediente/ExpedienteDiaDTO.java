package dev.vitor.barbearia.ProjetoBarber.expediente;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;

/**
 * Expediente de um dia da semana. {@code diaSemana}: 1 = segunda-feira ... 7 = domingo.
 * Quando {@code trabalha == false}, os horários são ignorados (folga fixa naquele dia).
 */
public record ExpedienteDiaDTO(
        @NotNull(message = "O dia da semana é obrigatório.")
        @Min(value = 1, message = "O dia da semana deve estar entre 1 (segunda) e 7 (domingo).")
        @Max(value = 7, message = "O dia da semana deve estar entre 1 (segunda) e 7 (domingo).")
        Integer diaSemana,

        @NotNull(message = "Informe se o barbeiro trabalha neste dia.")
        Boolean trabalha,

        LocalTime horarioInicio,
        LocalTime horarioFim,
        LocalTime pausaInicio,
        LocalTime pausaFim
) {}
