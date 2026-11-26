package dev.vitor.barbearia.ProjetoBarber.senha;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface TokenRedefinicaoSenhaRepository extends JpaRepository<TokenRedefinicaoSenhaModel, Long> {

    /** Trava a linha para que dois envios simultâneos do mesmo link não redefinam a senha duas vezes. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT t FROM TokenRedefinicaoSenhaModel t WHERE t.tokenHash = :tokenHash")
    Optional<TokenRedefinicaoSenhaModel> findByTokenHashComLock(@Param("tokenHash") String tokenHash);

    Optional<TokenRedefinicaoSenhaModel> findByTokenHash(String tokenHash);

    long countByUsuarioIdAndOrigemAndCriadoEmAfter(
            Long usuarioId, TokenRedefinicaoSenhaModel.Origem origem, LocalDateTime referencia);

    /** Invalida todos os links ainda abertos do usuário (só o mais recente vale). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE TokenRedefinicaoSenhaModel t SET t.usadoEm = :agora
            WHERE t.usuarioId = :usuarioId AND t.usadoEm IS NULL
            """)
    int invalidarAbertosDoUsuario(@Param("usuarioId") Long usuarioId, @Param("agora") LocalDateTime agora);

    /** Remove fisicamente tokens já expirados ou utilizados antigos (higienização periódica). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            DELETE FROM TokenRedefinicaoSenhaModel t
            WHERE t.expiraEm < :limiteExpirado
               OR (t.usadoEm IS NOT NULL AND t.usadoEm < :limiteUsado)
            """)
    int deletarExpiradosOuUsadosAntes(
            @Param("limiteExpirado") LocalDateTime limiteExpirado,
            @Param("limiteUsado") LocalDateTime limiteUsado);
}
