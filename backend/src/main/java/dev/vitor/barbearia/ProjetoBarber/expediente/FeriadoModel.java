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

import java.time.LocalDate;

/** Dia em que a barbearia inteira fica fechada (feriado, recesso etc.). */
@Entity
@Table(name = "feriado")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FeriadoModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private LocalDate data;

    @Column(nullable = false, length = 120)
    private String descricao;
}
