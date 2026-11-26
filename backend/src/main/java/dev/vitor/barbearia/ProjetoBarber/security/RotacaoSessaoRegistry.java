package dev.vitor.barbearia.ProjetoBarber.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rotação de sessão no {@code POST /api/auth/refresh} com detecção de reuso.
 *
 * <p>Cada token (identificado pelo {@code jti}) só pode ser trocado por um novo UMA vez. Depois da troca:</p>
 * <ul>
 *   <li>o token antigo deixa de ser aceito em qualquer requisição (após a janela de tolerância);</li>
 *   <li>uma nova tentativa de refresh com ele indica que duas partes possuem o mesmo token (ex.: token
 *       vazado sendo renovado em paralelo). Nesse caso todas as sessões da conta são revogadas.</li>
 * </ul>
 *
 * <p>A janela de tolerância ({@link #JANELA_TOLERANCIA}) evita derrubar o usuário quando duas abas
 * duplicadas (que compartilham o mesmo token no sessionStorage) renovam quase ao mesmo tempo.</p>
 *
 * <p>Estado em memória: adequado à implantação atual (1 instância do backend na VPS). Entradas expiram
 * junto com o token (no máximo {@code JWT_EXPIRATION_HOURS}); um reinício apenas esquece os tokens já
 * trocados, sem afetar a revogação por {@code tokenVersion}. Com 2+ instâncias, mover para o banco.</p>
 */
@Component
public class RotacaoSessaoRegistry {

    public static final Duration JANELA_TOLERANCIA = Duration.ofSeconds(60);
    private static final int MAX_ENTRADAS = 50_000;

    public enum ResultadoUso { PRIMEIRO_USO, REUSO_TOLERADO, REUSO_DETECTADO }

    private record Consumo(Instant consumidoEm, Instant expiraEm) {}

    private final ConcurrentHashMap<String, Consumo> consumidos = new ConcurrentHashMap<>();
    private final Clock clock;

    @Autowired
    public RotacaoSessaoRegistry(Clock clock) {
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    public RotacaoSessaoRegistry() {
        this(Clock.systemUTC());
    }

    /**
     * Registra que o token {@code jti} foi trocado por um novo. Tokens sem {@code jti} (legados) são
     * tratados como primeiro uso para não quebrar sessões antigas.
     */
    public ResultadoUso registrarUso(String jti, Instant expiraEm) {
        if (jti == null || jti.isBlank()) {
            return ResultadoUso.PRIMEIRO_USO;
        }
        Instant agora = Instant.now(clock);
        if (consumidos.size() >= MAX_ENTRADAS) {
            removerExpirados(agora);
        }
        Instant expiracao = expiraEm != null ? expiraEm : agora.plus(Duration.ofHours(24));
        Consumo anterior = consumidos.putIfAbsent(jti, new Consumo(agora, expiracao));
        if (anterior == null) {
            return ResultadoUso.PRIMEIRO_USO;
        }
        return dentroDaTolerancia(anterior, agora) ? ResultadoUso.REUSO_TOLERADO : ResultadoUso.REUSO_DETECTADO;
    }

    /** Token já trocado por um novo e fora da janela de tolerância: não deve mais ser aceito. */
    public boolean isSubstituido(String jti) {
        if (jti == null || jti.isBlank()) {
            return false;
        }
        Consumo consumo = consumidos.get(jti);
        return consumo != null && !dentroDaTolerancia(consumo, Instant.now(clock));
    }

    private static boolean dentroDaTolerancia(Consumo consumo, Instant agora) {
        return !agora.isAfter(consumo.consumidoEm().plus(JANELA_TOLERANCIA));
    }

    private void removerExpirados(Instant agora) {
        consumidos.entrySet().removeIf(e -> e.getValue().expiraEm().isBefore(agora));
    }
}
