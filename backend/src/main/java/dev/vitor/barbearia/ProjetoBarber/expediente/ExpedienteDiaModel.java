package dev.vitor.barbearia.ProjetoBarber.expediente;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalTime;

/**
 * Expediente de um barbeiro em um dia da semana específico. Sobrescreve o horário padrão do
 * cadastro do barbeiro naquele dia; dias sem registro continuam usando o horário padrão.
 */
@Entity
@Table(name = "barbeiro_expediente_dia")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExpedienteDiaModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "barbeiro_id", nullable = false)
    private Long barbeiroId;

    /** ISO-8601: 1 = segunda-feira ... 7 = domingo (igual a {@link java.time.DayOfWeek#getValue()}). */
    @Column(name = "dia_semana", nullable = false)
    private Short diaSemana;

    @Column(nullable = false)
    private Boolean trabalha;

    @Column(name = "horario_inicio")
    private LocalTime horarioInicio;

    @Column(name = "horario_fim")
    private LocalTime horarioFim;

    @Column(name = "pausa_inicio")
    private LocalTime pausaInicio;

    @Column(name = "pausa_fim")
    private LocalTime pausaFim;
}
