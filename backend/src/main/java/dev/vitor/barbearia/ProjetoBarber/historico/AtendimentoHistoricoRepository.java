package dev.vitor.barbearia.ProjetoBarber.historico;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * Consultas do histórico. Todos os períodos usam intervalo semiaberto:
 * {@code inicio} (inclusivo) até {@code fim} (exclusivo).
 * As agregações são feitas no banco (GROUP BY) para escalar com o volume de dados.
 */
@Repository
public interface AtendimentoHistoricoRepository extends JpaRepository<AtendimentoHistoricoModel, Long> {

    boolean existsByAgendamentoId(Long agendamentoId);

    long countByClienteId(Long clienteId);

    List<AtendimentoHistoricoModel> findByClienteIdOrderByDataHoraAtendimentoDesc(Long clienteId);

    /** [clienteId, totalConcluidos] */
    @Query("""
            SELECT h.clienteId, COUNT(h)
            FROM AtendimentoHistoricoModel h
            WHERE h.clienteId IN :clienteIds
            GROUP BY h.clienteId
            """)
    List<Object[]> countConcluidosPorClienteIds(@Param("clienteIds") Collection<Long> clienteIds);

    @Query("""
            SELECT h FROM AtendimentoHistoricoModel h
            WHERE h.dataHoraAtendimento >= :inicio AND h.dataHoraAtendimento < :fim
              AND (:barbeiroId IS NULL OR h.barbeiroId = :barbeiroId)
              AND (:servicoId IS NULL OR h.servicoId = :servicoId)
            """)
    Page<AtendimentoHistoricoModel> buscarPorPeriodo(
            @Param("inicio") LocalDateTime inicio,
            @Param("fim") LocalDateTime fim,
            @Param("barbeiroId") Long barbeiroId,
            @Param("servicoId") Long servicoId,
            Pageable pageable);

    /** [formaPagamento, quantidade, totalPago, totalComissao] */
    @Query("""
            SELECT h.formaPagamento, COUNT(h), SUM(h.valorPago), SUM(h.valorComissao)
            FROM AtendimentoHistoricoModel h
            WHERE h.dataHoraAtendimento >= :inicio AND h.dataHoraAtendimento < :fim
            GROUP BY h.formaPagamento
            """)
    List<Object[]> totalizarPorFormaPagamento(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim);

    /** [barbeiroId, barbeiroNome, quantidade, totalPago, totalComissao] */
    @Query("""
            SELECT h.barbeiroId, MAX(h.barbeiroNome), COUNT(h), SUM(h.valorPago), SUM(h.valorComissao)
            FROM AtendimentoHistoricoModel h
            WHERE h.dataHoraAtendimento >= :inicio AND h.dataHoraAtendimento < :fim
            GROUP BY h.barbeiroId
            ORDER BY SUM(h.valorPago) DESC
            """)
    List<Object[]> totalizarPorBarbeiro(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim);

    /**
     * [servicoId, servicoNome, quantidade, totalPago]. Agrupamento por COMBO/serviço principal: um
     * atendimento "Corte + Barba" é uma linha própria (servicoNome = descrição do combo, servicoId = serviço
     * principal) com o valor total do combo; não há rateio por serviço individual.
     */
    @Query("""
            SELECT h.servicoId, h.servicoNome, COUNT(h), SUM(h.valorPago)
            FROM AtendimentoHistoricoModel h
            WHERE h.dataHoraAtendimento >= :inicio AND h.dataHoraAtendimento < :fim
            GROUP BY h.servicoId, h.servicoNome
            ORDER BY COUNT(h) DESC
            """)
    List<Object[]> totalizarPorServico(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim);

    /** [barbeiroId, servicoId, servicoNome, quantidade, totalPago, totalComissao] */
    @Query("""
            SELECT h.barbeiroId, h.servicoId, h.servicoNome, COUNT(h), SUM(h.valorPago), SUM(h.valorComissao)
            FROM AtendimentoHistoricoModel h
            WHERE h.dataHoraAtendimento >= :inicio AND h.dataHoraAtendimento < :fim
            GROUP BY h.barbeiroId, h.servicoId, h.servicoNome
            """)
    List<Object[]> totalizarPorBarbeiroEServico(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim);

    /** [servicoId, servicoNome, quantidade, totalPago, totalComissao] filtrado diretamente por barbeiroId no SQL. */
    @Query("""
            SELECT h.servicoId, h.servicoNome, COUNT(h), SUM(h.valorPago), SUM(h.valorComissao)
            FROM AtendimentoHistoricoModel h
            WHERE h.barbeiroId = :barbeiroId
              AND h.dataHoraAtendimento >= :inicio AND h.dataHoraAtendimento < :fim
            GROUP BY h.servicoId, h.servicoNome
            ORDER BY COUNT(h) DESC
            """)
    List<Object[]> totalizarPorServicoDoBarbeiro(
            @Param("barbeiroId") Long barbeiroId,
            @Param("inicio") LocalDateTime inicio,
            @Param("fim") LocalDateTime fim);

    /** Snapshot do nome do barbeiro no período (para barbeiros removidos do cadastro ativo), filtrado no SQL. */
    @Query("""
            SELECT MAX(h.barbeiroNome)
            FROM AtendimentoHistoricoModel h
            WHERE h.barbeiroId = :barbeiroId
              AND h.dataHoraAtendimento >= :inicio AND h.dataHoraAtendimento < :fim
            """)
    java.util.Optional<String> buscarNomeBarbeiroNoHistorico(
            @Param("barbeiroId") Long barbeiroId,
            @Param("inicio") LocalDateTime inicio,
            @Param("fim") LocalDateTime fim);

    /** [data (LocalDate), quantidade (Long), totalPago (BigDecimal)] — evolução diária agrupada no SQL. */
    @Query("""
            SELECT CAST(h.dataHoraAtendimento AS LocalDate), COUNT(h), SUM(h.valorPago)
            FROM AtendimentoHistoricoModel h
            WHERE h.dataHoraAtendimento >= :inicio AND h.dataHoraAtendimento < :fim
            GROUP BY CAST(h.dataHoraAtendimento AS LocalDate)
            ORDER BY CAST(h.dataHoraAtendimento AS LocalDate) ASC
            """)
    List<Object[]> totalizarPorDia(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim);

    /**
     * Anonimiza o nome do cliente nos snapshots financeiros (LGPD art. 16: os valores são mantidos
     * por obrigação legal, mas sem identificar o titular). SQL nativo porque a entidade é @Immutable.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE atendimento_historico SET cliente_nome = :nomeAnonimo WHERE cliente_id = :clienteId", nativeQuery = true)
    int anonimizarNomeCliente(@Param("clienteId") Long clienteId, @Param("nomeAnonimo") String nomeAnonimo);
}
