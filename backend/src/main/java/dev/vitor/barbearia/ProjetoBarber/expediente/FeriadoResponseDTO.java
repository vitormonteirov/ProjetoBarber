package dev.vitor.barbearia.ProjetoBarber.expediente;

import java.time.LocalDate;

/**
 * @param agendamentosAtivosNoDia preenchido apenas na criação: quantos agendamentos AGENDADO já
 *                                existem na data (precisam ser remarcados/avisados manualmente).
 */
public record FeriadoResponseDTO(Long id, LocalDate data, String descricao, Long agendamentosAtivosNoDia) {

    static FeriadoResponseDTO of(FeriadoModel model, Long agendamentosAtivosNoDia) {
        return new FeriadoResponseDTO(model.getId(), model.getData(), model.getDescricao(), agendamentosAtivosNoDia);
    }
}
