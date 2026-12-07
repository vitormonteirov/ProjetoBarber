package dev.vitor.barbearia.ProjetoBarber.agendamento;

import org.springframework.data.jpa.repository.Modifying;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface AgendamentoRepository extends JpaRepository<AgendamentoModel, Long> {

    @Override
    @NonNull
    @EntityGraph(attributePaths = {"cliente", "barbeiro", "servico"})
    Optional<AgendamentoModel> findById(@NonNull Long id);

    /**
     * Trava pessimista na linha do agendamento (sem outer join para compatibilidade com PostgreSQL FOR UPDATE),
     * usada em transições concorrentes de estado (cancelar, concluir, marcar no-show, remarcar).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT a FROM AgendamentoModel a WHERE a.id = :id")
    Optional<AgendamentoModel> findByIdWithLock(@Param("id") Long id);

    /**
     * Lê (sem lock) apenas o barbeiro do agendamento, para que a remarcação possa travar primeiro o
     * barbeiro e só depois o agendamento — mesma ordem usada na criação e na desativação.
     */
    @Query("SELECT a.barbeiro.id FROM AgendamentoModel a WHERE a.id = :id")
    Optional<Long> findBarbeiroIdById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"cliente", "barbeiro", "servico"})
    Optional<AgendamentoModel> findByIdempotencyKey(String idempotencyKey);

    @Override
    @NonNull
    @EntityGraph(attributePaths = {"cliente", "barbeiro", "servico"})
    Page<AgendamentoModel> findAll(@NonNull Pageable pageable);

    boolean existsByBarbeiroIdAndDataHoraAndStatus(Long barbeiroId, LocalDateTime dataHora, StatusAgendamento status);

    @Query("SELECT COUNT(a) > 0 FROM AgendamentoModel a WHERE a.barbeiro.id = :barbeiroId " +
           "AND a.status = :status " +
           "AND (:ignorarId IS NULL OR a.id != :ignorarId) " +
           "AND ((a.dataHora < :dataHoraFim AND COALESCE(a.dataHoraFim, a.dataHora) > :dataHoraInicio))")
    boolean existsConflitoHorarioBarbeiroIgnorandoId(
            @Param("barbeiroId") Long barbeiroId,
            @Param("dataHoraInicio") LocalDateTime dataHoraInicio,
            @Param("dataHoraFim") LocalDateTime dataHoraFim,
            @Param("status") StatusAgendamento status,
            @Param("ignorarId") Long ignorarId);

    default boolean existsConflitoHorarioBarbeiro(Long barbeiroId, LocalDateTime dataHoraInicio, LocalDateTime dataHoraFim, StatusAgendamento status) {
        return existsConflitoHorarioBarbeiroIgnorandoId(barbeiroId, dataHoraInicio, dataHoraFim, status, null);
    }

    @Query("SELECT COUNT(a) > 0 FROM AgendamentoModel a WHERE a.cliente.id = :clienteId " +
           "AND a.barbeiro.id = :barbeiroId " +
           "AND a.dataHora >= :inicioDia AND a.dataHora < :fimDiaExclusivo " +
           "AND a.status = :status")
    boolean existsByClienteIdAndBarbeiroIdAndDiaLimit(
            @Param("clienteId") Long clienteId,
            @Param("barbeiroId") Long barbeiroId,
            @Param("inicioDia") LocalDateTime inicioDia,
            @Param("fimDiaExclusivo") LocalDateTime fimDiaExclusivo,
            @Param("status") StatusAgendamento status);

    @EntityGraph(attributePaths = {"cliente", "barbeiro", "servico"})
    Page<AgendamentoModel> findByBarbeiroEmailIgnoreCase(String email, Pageable pageable);

    /**
     * Agenda de um barbeiro em um período (filtro aplicado no banco, ANTES da paginação). Sem isso a
     * página 0 trazia os agendamentos mais antigos de todo o histórico e a agenda do dia "sumia".
     */
    @EntityGraph(attributePaths = {"cliente", "barbeiro", "servico"})
    @Query(value = """
            SELECT a FROM AgendamentoModel a
            WHERE LOWER(a.barbeiro.email) = :email
              AND a.dataHora >= :inicio AND a.dataHora < :fimExclusivo
            """,
            countQuery = """
            SELECT COUNT(a) FROM AgendamentoModel a
            WHERE LOWER(a.barbeiro.email) = :email
              AND a.dataHora >= :inicio AND a.dataHora < :fimExclusivo
            """)
    Page<AgendamentoModel> findAgendaBarbeiroNoPeriodo(
            @Param("email") String email,
            @Param("inicio") LocalDateTime inicio,
            @Param("fimExclusivo") LocalDateTime fimExclusivo,
            Pageable pageable);

    @EntityGraph(attributePaths = {"cliente", "barbeiro", "servico"})
    @Query(value = """
            SELECT a FROM AgendamentoModel a
            WHERE LOWER(a.barbeiro.email) = :email
              AND a.dataHora >= :inicio AND a.dataHora < :fimExclusivo
              AND a.status = :status
            """,
            countQuery = """
            SELECT COUNT(a) FROM AgendamentoModel a
            WHERE LOWER(a.barbeiro.email) = :email
              AND a.dataHora >= :inicio AND a.dataHora < :fimExclusivo
              AND a.status = :status
            """)
    Page<AgendamentoModel> findAgendaBarbeiroNoPeriodoEStatus(
            @Param("email") String email,
            @Param("inicio") LocalDateTime inicio,
            @Param("fimExclusivo") LocalDateTime fimExclusivo,
            @Param("status") StatusAgendamento status,
            Pageable pageable);

    /** Agenda geral (Gestor) em um período, com filtro de status opcional (métodos separados). */
    @EntityGraph(attributePaths = {"cliente", "barbeiro", "servico"})
    @Query(value = """
            SELECT a FROM AgendamentoModel a
            WHERE a.dataHora >= :inicio AND a.dataHora < :fimExclusivo
            """,
            countQuery = """
            SELECT COUNT(a) FROM AgendamentoModel a
            WHERE a.dataHora >= :inicio AND a.dataHora < :fimExclusivo
            """)
    Page<AgendamentoModel> findNoPeriodo(
            @Param("inicio") LocalDateTime inicio,
            @Param("fimExclusivo") LocalDateTime fimExclusivo,
            Pageable pageable);

    @EntityGraph(attributePaths = {"cliente", "barbeiro", "servico"})
    @Query(value = """
            SELECT a FROM AgendamentoModel a
            WHERE a.dataHora >= :inicio AND a.dataHora < :fimExclusivo
              AND a.status = :status
            """,
            countQuery = """
            SELECT COUNT(a) FROM AgendamentoModel a
            WHERE a.dataHora >= :inicio AND a.dataHora < :fimExclusivo
              AND a.status = :status
            """)
    Page<AgendamentoModel> findNoPeriodoEStatus(
            @Param("inicio") LocalDateTime inicio,
            @Param("fimExclusivo") LocalDateTime fimExclusivo,
            @Param("status") StatusAgendamento status,
            Pageable pageable);

    @EntityGraph(attributePaths = {"cliente", "barbeiro", "servico"})
    Page<AgendamentoModel> findByClienteEmailIgnoreCase(String email, Pageable pageable);

    @Query("""
            SELECT a FROM AgendamentoModel a
            WHERE a.barbeiro.id = :barbeiroId
              AND a.dataHora >= :inicio AND a.dataHora < :fimExclusivo
              AND a.status = :status
            """)
    List<AgendamentoModel> findByBarbeiroIdAndPeriodoAndStatus(
            @Param("barbeiroId") Long barbeiroId,
            @Param("inicio") LocalDateTime inicio,
            @Param("fimExclusivo") LocalDateTime fimExclusivo,
            @Param("status") StatusAgendamento status);

    @Query("""
            SELECT COUNT(a) FROM AgendamentoModel a
            WHERE a.dataHora >= :inicio AND a.dataHora < :fimExclusivo
              AND a.status = :status
            """)
    long countPorPeriodoEStatus(
            @Param("inicio") LocalDateTime inicio,
            @Param("fimExclusivo") LocalDateTime fimExclusivo,
            @Param("status") StatusAgendamento status);

    /**
     * [status, total] no intervalo semiaberto [inicio, fimExclusivo). Uma única query substitui as
     * contagens separadas por status (dashboard e relatório do gestor).
     */
    @Query("""
            SELECT a.status, COUNT(a) FROM AgendamentoModel a
            WHERE a.dataHora >= :inicio AND a.dataHora < :fimExclusivo
            GROUP BY a.status
            """)
    List<Object[]> contarPorStatusNoPeriodo(
            @Param("inicio") LocalDateTime inicio,
            @Param("fimExclusivo") LocalDateTime fimExclusivo);

    long countByStatus(StatusAgendamento status);

    long countByClienteIdAndStatus(Long clienteId, StatusAgendamento status);

    /** Quantidade de agendamentos de um cliente em um status a partir de um instante (limite antiabuso). */
    long countByClienteIdAndStatusAndDataHoraAfter(Long clienteId, StatusAgendamento status, LocalDateTime referencia);

    /** [clienteId, totalStatus] */
    @Query("""
            SELECT a.cliente.id, COUNT(a)
            FROM AgendamentoModel a
            WHERE a.cliente.id IN :clienteIds AND a.status = :status
            GROUP BY a.cliente.id
            """)
    List<Object[]> countPorClienteIdsEStatus(
            @Param("clienteIds") Collection<Long> clienteIds,
            @Param("status") StatusAgendamento status);

    List<AgendamentoModel> findByStatus(StatusAgendamento status);

    @EntityGraph(attributePaths = {"cliente", "barbeiro", "servico"})
    Page<AgendamentoModel> findPageByStatus(StatusAgendamento status, Pageable pageable);

    /** Agendamentos futuros de um cliente em um status (usado na autoexclusão e desativação de conta). */
    List<AgendamentoModel> findByClienteIdAndStatusAndDataHoraAfter(Long clienteId, StatusAgendamento status, LocalDateTime referencia);

    /** Agendamentos futuros de um barbeiro em um status (usado no cancelamento em cascata ao desativar barbeiro). */
    List<AgendamentoModel> findByBarbeiroIdAndStatusAndDataHoraAfter(Long barbeiroId, StatusAgendamento status, LocalDateTime referencia);

    /** Lista completa de agendamentos de um cliente para portabilidade de dados (LGPD art. 18, V). */
    @EntityGraph(attributePaths = {"cliente", "barbeiro", "servico"})
    List<AgendamentoModel> findByClienteIdOrderByDataHoraDesc(Long clienteId);

    /** Remove notas livres (podem conter dados pessoais) de todos os agendamentos de um cliente (LGPD). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AgendamentoModel a SET a.notaAlteracao = NULL WHERE a.cliente.id = :clienteId AND a.notaAlteracao IS NOT NULL")
    int limparNotasDoCliente(@Param("clienteId") Long clienteId);
}

