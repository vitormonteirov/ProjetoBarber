package dev.vitor.barbearia.ProjetoBarber.cliente;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ClienteRepository extends JpaRepository<ClienteModel, Long> {
    Page<ClienteModel> findByAtivoTrue(Pageable pageable);
    Optional<ClienteModel> findByIdAndAtivoTrue(Long id);
    Optional<ClienteModel> findByEmail(String email);
    Optional<ClienteModel> findByEmailIgnoreCase(String email);
    boolean existsByEmail(String email);
    boolean existsByEmailIgnoreCase(String email);

    /**
     * Busca paginada por trecho de nome, e-mail ou telefone (o balcão encontra qualquer cliente em vez
     * de ficar limitado aos primeiros 100). {@code padrao} já vem em minúsculas, com curingas escapados
     * e envolto em '%'. {@code digitos} é o padrão só com números do telefone (sem dígitos no termo,
     * recebe um valor sem números que nunca casa). O telefone é normalizado com REPLACE
     * (e não FUNCTION(regexp_replace)): o Hibernate 7 tipa FUNCTION como Object e recusa o LIKE.
     */
    @Query("""
            SELECT c FROM ClienteModel c
            WHERE (:apenasAtivos = false OR c.ativo = true)
              AND (LOWER(c.nome) LIKE :padrao ESCAPE '\\'
                   OR LOWER(c.email) LIKE :padrao ESCAPE '\\'
                   OR REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(
                          c.telefone, '(', ''), ')', ''), '-', ''), ' ', ''), '+', ''), '.', '') LIKE :digitos)
            """)
    Page<ClienteModel> buscar(
            @Param("padrao") String padrao,
            @Param("digitos") String digitos,
            @Param("apenasAtivos") boolean apenasAtivos,
            Pageable pageable);

    /**
     * Trava pessimista na linha do cliente (PostgreSQL FOR UPDATE, timeout 5s). Serializa operações
     * que dependem da contagem de atendimentos do cliente (ex.: concessão do desconto de fidelidade).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT c FROM ClienteModel c WHERE c.id = :id")
    Optional<ClienteModel> findByIdWithLock(@Param("id") Long id);

    /**
     * Lê o status direto do banco (consulta escalar não reaproveita a entidade já carregada no contexto
     * de persistência). Usada após {@link #findByIdWithLock} para enxergar uma desativação recém-commitada.
     */
    @Query("SELECT c.ativo FROM ClienteModel c WHERE c.id = :id")
    Optional<Boolean> findAtivoById(@Param("id") Long id);
}
