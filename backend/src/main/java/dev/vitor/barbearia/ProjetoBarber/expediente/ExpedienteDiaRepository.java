package dev.vitor.barbearia.ProjetoBarber.expediente;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ExpedienteDiaRepository extends JpaRepository<ExpedienteDiaModel, Long> {

    List<ExpedienteDiaModel> findByBarbeiroIdOrderByDiaSemanaAsc(Long barbeiroId);

    Optional<ExpedienteDiaModel> findByBarbeiroIdAndDiaSemana(Long barbeiroId, Short diaSemana);

    @Modifying
    @Query("DELETE FROM ExpedienteDiaModel e WHERE e.barbeiroId = :barbeiroId")
    void deleteByBarbeiroId(@Param("barbeiroId") Long barbeiroId);
}
