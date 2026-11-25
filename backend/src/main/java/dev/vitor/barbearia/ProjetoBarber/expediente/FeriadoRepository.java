package dev.vitor.barbearia.ProjetoBarber.expediente;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface FeriadoRepository extends JpaRepository<FeriadoModel, Long> {

    Optional<FeriadoModel> findByData(LocalDate data);

    boolean existsByData(LocalDate data);

    List<FeriadoModel> findByDataGreaterThanEqualOrderByDataAsc(LocalDate data);
}
