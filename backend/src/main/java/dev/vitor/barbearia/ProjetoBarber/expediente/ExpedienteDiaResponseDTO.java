package dev.vitor.barbearia.ProjetoBarber.expediente;

import java.time.LocalTime;

/**
 * @param diaSemana     1 = segunda-feira ... 7 = domingo
 * @param personalizado false quando o dia ainda usa o horário padrão do cadastro do barbeiro
 */
public record ExpedienteDiaResponseDTO(
        int diaSemana,
        String nomeDia,
        boolean trabalha,
        LocalTime horarioInicio,
        LocalTime horarioFim,
        LocalTime pausaInicio,
        LocalTime pausaFim,
        boolean personalizado
) {}
