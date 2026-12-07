package dev.vitor.barbearia.ProjetoBarber.security;

import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.LockedException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Proteção contra força bruta distribuída (credential stuffing) por conta/e-mail.
 * Bloqueia temporariamente tentativas de login após N falhas consecutivas na mesma conta,
 * complementando o RateLimitingFilter por IP. Mapa limitado para prevenir OOM.
 */
@Service
@Slf4j
public class LoginAttemptService {

    private static final int MAX_TRACKED_ACCOUNTS = 10_000;

    private final Clock clock;
    private final int maxFailedAttempts;
    private final Duration lockDuration;
    private final Map<String, AttemptState> attempts = new ConcurrentHashMap<>();

    @Autowired
    public LoginAttemptService(
            Clock clock,
            @Value("${app.security.login.max-failed-attempts:5}") int maxFailedAttempts,
            @Value("${app.security.login.lock-minutes:15}") long lockMinutes) {
        this.clock = clock != null ? clock : Clock.systemUTC();
        this.maxFailedAttempts = Math.max(1, maxFailedAttempts);
        this.lockDuration = Duration.ofMinutes(Math.max(1L, lockMinutes));
    }

    public void verificarNaoBloqueado(String email) {
        String key = SecurityUtils.normalizeEmail(email);
        if (key == null) {
            return;
        }
        AttemptState state = attempts.get(key);
        if (state == null) {
            return;
        }
        Instant now = Instant.now(clock);
        if (state.lockedUntil != null) {
            if (now.isBefore(state.lockedUntil)) {
                log.warn("[AUTH LOCKOUT] Tentativa bloqueada para conta temporariamente travada: {}",
                        SecurityUtils.maskEmail(key));
                throw new LockedException(
                        "Conta temporariamente bloqueada devido a múltiplas tentativas inválidas. Tente novamente em alguns minutos.");
            }
            attempts.remove(key, state);
        }
    }

    /**
     * Reserva atomicamente uma tentativa de login ANTES de validar a senha: confere o bloqueio e já
     * contabiliza a tentativa numa única operação do mapa. Antes, a checagem e o registro da falha
     * eram separados pelo BCrypt, então N requisições simultâneas passavam todas pela checagem e
     * testavam N senhas, ignorando o limite. Um login bem-sucedido zera o contador
     * ({@link #registrarSucesso}); uma falha não precisa ser registrada de novo.
     */
    public void reservarTentativa(String email) {
        String key = SecurityUtils.normalizeEmail(email);
        if (key == null) {
            return;
        }
        Instant now = Instant.now(clock);
        if (!garantirEspaco(key, now)) {
            return;
        }
        boolean[] bloqueado = {false};
        attempts.compute(key, (k, existing) -> {
            if (existing != null && existing.isLockedAt(now)) {
                bloqueado[0] = true;
                return existing;
            }
            return proximoEstado(k, existing, now);
        });
        if (bloqueado[0]) {
            log.warn("[AUTH LOCKOUT] Tentativa bloqueada para conta temporariamente travada: {}",
                    SecurityUtils.maskEmail(key));
            throw new LockedException(
                    "Conta temporariamente bloqueada devido a múltiplas tentativas inválidas. Tente novamente em alguns minutos.");
        }
    }

    /** Falha de uma tentativa já contabilizada por {@link #reservarTentativa}: só atualiza a métrica. */
    public void registrarFalhaReservada() {
        io.micrometer.core.instrument.Metrics.counter("barber.auth.login.falhas").increment();
    }

    public void registrarFalha(String email) {
        io.micrometer.core.instrument.Metrics.counter("barber.auth.login.falhas").increment();
        String key = SecurityUtils.normalizeEmail(email);
        if (key == null) {
            return;
        }
        Instant now = Instant.now(clock);
        if (!garantirEspaco(key, now)) {
            return;
        }
        attempts.compute(key, (k, existing) -> proximoEstado(k, existing, now));
    }

    private AttemptState proximoEstado(String k, AttemptState existing, Instant now) {
        if (existing == null || existing.isExpired(now, lockDuration)) {
            int failures = 1;
            Instant lockedUntil = failures >= maxFailedAttempts ? now.plus(lockDuration) : null;
            return new AttemptState(failures, now, lockedUntil);
        }
        int failures = existing.failures + 1;
        Instant lockedUntil = failures >= maxFailedAttempts ? now.plus(lockDuration) : null;
        if (lockedUntil != null && existing.lockedUntil == null) {
            log.warn("[AUTH LOCKOUT] Conta bloqueada por {} min após {} falhas consecutivas: {}",
                    lockDuration.toMinutes(), failures, SecurityUtils.maskEmail(k));
        }
        return new AttemptState(failures, now, lockedUntil);
    }

    /** @return {@code false} se o mapa está cheio só com bloqueios vigentes e a conta não pode ser rastreada. */
    private boolean garantirEspaco(String key, Instant now) {
        if (attempts.size() < MAX_TRACKED_ACCOUNTS || attempts.containsKey(key)) {
            return true;
        }
        evictExpired(now);
        if (attempts.size() >= MAX_TRACKED_ACCOUNTS) {
            // Nunca descarta bloqueios ativos (antes: attempts.clear(), que liberava de uma vez
            // todas as contas travadas — um atacante enchia o mapa com e-mails aleatórios para
            // destravar a conta-alvo). Sacrifica só contadores de falha sem bloqueio vigente.
            evictUnlocked(now);
        }
        if (attempts.size() >= MAX_TRACKED_ACCOUNTS) {
            // Mapa ocupado só por bloqueios vigentes: não rastreia a nova conta (o rate limit por
            // IP continua valendo) em vez de crescer sem limite ou soltar bloqueios existentes.
            log.warn("[AUTH LOCKOUT] Limite de {} contas rastreadas atingido; tentativa não registrada para {}",
                    MAX_TRACKED_ACCOUNTS, SecurityUtils.maskEmail(key));
            return false;
        }
        return true;
    }

    public void registrarSucesso(String email) {
        String key = SecurityUtils.normalizeEmail(email);
        if (key != null) {
            attempts.remove(key);
        }
    }

    public void resetAll() {
        attempts.clear();
    }

    private void evictExpired(Instant now) {
        attempts.entrySet().removeIf(e -> e.getValue().isExpired(now, lockDuration));
    }

    private void evictUnlocked(Instant now) {
        attempts.entrySet().removeIf(e -> !e.getValue().isLockedAt(now));
    }

    private record AttemptState(int failures, Instant lastFailureAt, Instant lockedUntil) {
        boolean isExpired(Instant now, Duration lockDuration) {
            if (lockedUntil != null) {
                return !now.isBefore(lockedUntil);
            }
            return lastFailureAt.plus(lockDuration).isBefore(now);
        }

        boolean isLockedAt(Instant now) {
            return lockedUntil != null && now.isBefore(lockedUntil);
        }
    }
}
