package dev.vitor.barbearia.ProjetoBarber.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rotação de sessão no {@code POST /api/auth/refresh} com detecção de reuso.
 *
 * <p>Cada token (identificado pelo {@code jti}) só pode ser trocado por um novo UMA vez. Depois da troca:</p>
 * <ul>
 *   <li>o token antigo deixa de ser aceito em qualquer requisição (após a janela de tolerância);</li>
 *   <li>uma nova tentativa de refresh com ele, vinda de OUTRO dispositivo (IP + User-Agent diferentes
 *       de quem fez a troca), indica token vazado sendo renovado em paralelo: todas as sessões da conta
 *       são revogadas ({@link ResultadoUso#REUSO_DETECTADO});</li>
 *   <li>vinda do MESMO dispositivo, é quase sempre uma aba duplicada/restaurada que ficou com o token
 *       velho no sessionStorage, ou um retry de refresh cuja resposta se perdeu: apenas aquele token é
 *       recusado ({@link ResultadoUso#REUSO_MESMO_DISPOSITIVO}), sem derrubar o celular e as outras abas.</li>
 * </ul>
 *
 * <p>A janela de tolerância ({@link #JANELA_TOLERANCIA}) evita derrubar o usuário quando duas abas
 * duplicadas (que compartilham o mesmo token no sessionStorage) renovam quase ao mesmo tempo.</p>
 *
 * <p>O dispositivo é guardado apenas como hash SHA-256 truncado de IP + User-Agent (sem dado pessoal em claro).</p>
 *
 * <p>Estado em memória: adequado à implantação atual (1 instância do backend na VPS). Entradas expiram
 * junto com o token (no máximo {@code JWT_EXPIRATION_HOURS}); um reinício apenas esquece os tokens já
 * trocados, sem afetar a revogação por {@code tokenVersion}. Com 2+ instâncias, mover para o banco.</p>
 */
@Component
public class RotacaoSessaoRegistry {

    public static final Duration JANELA_TOLERANCIA = Duration.ofSeconds(60);
    static final int MAX_ENTRADAS = 50_000;

    public enum ResultadoUso { PRIMEIRO_USO, REUSO_TOLERADO, REUSO_MESMO_DISPOSITIVO, REUSO_DETECTADO }

    private record Consumo(Instant consumidoEm, Instant expiraEm, String dispositivo) {}

    private final ConcurrentHashMap<String, Consumo> consumidos = new ConcurrentHashMap<>();
    private final Clock clock;

    @Autowired
    public RotacaoSessaoRegistry(Clock clock) {
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    public RotacaoSessaoRegistry() {
        this(Clock.systemUTC());
    }

    public ResultadoUso registrarUso(String jti, Instant expiraEm) {
        return registrarUso(jti, expiraEm, null);
    }

    /**
     * Registra que o token {@code jti} foi trocado por um novo. Tokens sem {@code jti} (legados) são
     * tratados como primeiro uso para não quebrar sessões antigas.
     *
     * @param dispositivo impressão digital do dispositivo (ver {@link #impressaoDispositivo}); {@code null}
     *                    faz todo reuso fora da tolerância ser tratado como {@link ResultadoUso#REUSO_DETECTADO}
     */
    public ResultadoUso registrarUso(String jti, Instant expiraEm, String dispositivo) {
        if (jti == null || jti.isBlank()) {
            return ResultadoUso.PRIMEIRO_USO;
        }
        Instant agora = Instant.now(clock);
        if (consumidos.size() >= MAX_ENTRADAS && !consumidos.containsKey(jti)) {
            liberarEspaco(agora);
        }
        Instant expiracao = expiraEm != null ? expiraEm : agora.plus(Duration.ofHours(24));
        Consumo anterior = consumidos.putIfAbsent(jti, new Consumo(agora, expiracao, dispositivo));
        if (anterior == null) {
            return ResultadoUso.PRIMEIRO_USO;
        }
        if (dentroDaTolerancia(anterior, agora)) {
            return ResultadoUso.REUSO_TOLERADO;
        }
        return anterior.dispositivo() != null && Objects.equals(anterior.dispositivo(), dispositivo)
                ? ResultadoUso.REUSO_MESMO_DISPOSITIVO
                : ResultadoUso.REUSO_DETECTADO;
    }

    /** Token já trocado por um novo e fora da janela de tolerância: não deve mais ser aceito. */
    public boolean isSubstituido(String jti) {
        if (jti == null || jti.isBlank()) {
            return false;
        }
        Consumo consumo = consumidos.get(jti);
        return consumo != null && !dentroDaTolerancia(consumo, Instant.now(clock));
    }

    /**
     * Hash curto de IP real (resolvido pelo {@link RateLimitingFilter}) + User-Agent. Não identifica a
     * pessoa, só diferencia "a mesma instalação do navegador/app" de "outra máquina".
     */
    public static String impressaoDispositivo(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        Object ip = request.getAttribute(RateLimitingFilter.CLIENT_IP_ATTRIBUTE);
        String ipCliente = ip instanceof String s && !s.isBlank() ? s : request.getRemoteAddr();
        String userAgent = request.getHeader("User-Agent");
        String base = (ipCliente != null ? ipCliente : "") + "|" + (userAgent != null ? userAgent : "");
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(base.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }

    int tamanho() {
        return consumidos.size();
    }

    private static boolean dentroDaTolerancia(Consumo consumo, Instant agora) {
        return !agora.isAfter(consumo.consumidoEm().plus(JANELA_TOLERANCIA));
    }

    /**
     * Mantém o mapa limitado: remove os expirados e, se ainda estiver cheio (ex.: refresh em loop
     * para inflar a memória), descarta os 10% mais antigos. Um token antigo esquecido volta a valer
     * apenas até o próprio vencimento, e a revogação por tokenVersion não é afetada.
     */
    private void liberarEspaco(Instant agora) {
        consumidos.entrySet().removeIf(e -> e.getValue().expiraEm().isBefore(agora));
        if (consumidos.size() < MAX_ENTRADAS) {
            return;
        }
        int remover = Math.max(1, MAX_ENTRADAS / 10);
        consumidos.entrySet().stream()
                .sorted(Comparator.comparing((Map.Entry<String, Consumo> e) -> e.getValue().consumidoEm()))
                .limit(remover)
                .map(Map.Entry::getKey)
                .toList()
                .forEach(consumidos::remove);
    }
}
