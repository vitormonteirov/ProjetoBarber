package dev.vitor.barbearia.ProjetoBarber.expediente;

import java.time.LocalTime;

/**
 * Jornada efetiva de um barbeiro em uma data concreta, já considerando feriados, folgas semanais
 * e o horário padrão do cadastro.
 *
 * @param aberto       se o barbeiro atende nesta data
 * @param motivoFechado motivo legível quando {@code aberto == false} (ex.: "Feriado: Natal")
 * @param pausaInicio  pode ser nulo (sem pausa)
 */
public record JornadaDia(
        boolean aberto,
        String motivoFechado,
        LocalTime inicio,
        LocalTime fim,
        LocalTime pausaInicio,
        LocalTime pausaFim
) {
    public static JornadaDia fechado(String motivo) {
        return new JornadaDia(false, motivo, null, null, null, null);
    }

    public static JornadaDia aberto(LocalTime inicio, LocalTime fim, LocalTime pausaInicio, LocalTime pausaFim) {
        boolean temPausa = pausaInicio != null && pausaFim != null;
        return new JornadaDia(true, null, inicio, fim, temPausa ? pausaInicio : null, temPausa ? pausaFim : null);
    }

    public boolean temPausa() {
        return pausaInicio != null && pausaFim != null;
    }
}
