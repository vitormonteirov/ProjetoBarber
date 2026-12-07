package dev.vitor.barbearia.ProjetoBarber.security;

import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * Consulta única usada pelo {@link SecurityFilter} a cada requisição autenticada: carrega o usuário e,
 * na MESMA query, quantos perfis vinculados (barbeiro/cliente) estão inativos. Substitui as 2 consultas
 * separadas (usuário + perfil), que custavam 2 round-trips/checkouts do HikariCP por requisição.
 *
 * <p>Fica no pacote {@code security} (e não em {@code usuario}) para manter {@code usuario/} como folha
 * do grafo de pacotes.</p>
 */
public interface SessaoUsuarioRepository extends Repository<UsuarioModel, Long> {

    /** Linhas [UsuarioModel, barbeirosInativos (Long), clientesInativos (Long)] — no máximo 1 (LOWER(email) único). */
    @Query("""
            SELECT u,
                   (SELECT COUNT(b) FROM BarbeiroModel b WHERE LOWER(b.email) = LOWER(u.email) AND b.ativo = false),
                   (SELECT COUNT(c) FROM ClienteModel c WHERE LOWER(c.email) = LOWER(u.email) AND c.ativo = false)
            FROM UsuarioModel u
            WHERE LOWER(u.email) = :email
            """)
    List<Object[]> carregarSessao(@Param("email") String emailNormalizado);
}
