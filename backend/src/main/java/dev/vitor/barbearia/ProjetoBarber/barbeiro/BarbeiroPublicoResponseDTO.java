package dev.vitor.barbearia.ProjetoBarber.barbeiro;

import java.time.LocalTime;

public record BarbeiroPublicoResponseDTO(
        Long id,
        String nome,
        Boolean ativo,
        LocalTime horarioInicioExpediente,
        LocalTime horarioFimExpediente,
        LocalTime horarioInicioPausa,
        LocalTime horarioFimPausa
) {
}
