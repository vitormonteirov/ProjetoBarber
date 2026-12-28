package dev.vitor.barbearia.ProjetoBarber.security;

import dev.vitor.barbearia.ProjetoBarber.exceptions.LoginEmEsperaException;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Proteção contra força bruta distribuída (credential stuffing) por conta/e-mail.
 * Aplica espera progressiva a partir da N-ésima falha consecutiva (30s, 1min, 5min e depois o teto,
 * 15min por padrão), complementando o RateLimitingFilter por IP. O contador sobrevive ao fim da
 * espera — senão cada espera curta devolveria N tentativas livres a um atacante — e só zera com
 * login bem-sucedido, redefinição de senha ou {@link #MEMORIA_FALHAS} sem novas tentativas.
 * Mapa limitado para prevenir OOM.
 */
@Service
@Slf4j
public class LoginAttemptService {

    private static final int MAX_TRACKED_ACCOUNTS = 10_000;

    /** Esperas antes de chegar ao teto (app.security.login.lock-minutes). */
    private static final List<Duration> ESPERAS_INICIAIS =
            List.of(Duration.ofSeconds(30), Duration.ofMinutes(1), Duration.ofMinutes(5));

    /** Tempo sem novas tentativas até esquecer as falhas anteriores (nunca menor que a espera máxima). */
    private static final Duration MEMORIA_FALHAS = Duration.ofHours(2);

    private final Clock clock;
    private final int maxFailedAttempts;
    private final Duration esperaMaxima;
    private final Duration memoriaFalhas;
    private final Map<String, AttemptState> attempts = new ConcurrentHashMap<>();

    @Autowired
    public LoginAttemptService(
            Clock clock,
            @Value("${app.security.login.max-failed-attempts:5}") int maxFailedAttempts,
            @Value("${app.security.login.lock-minutes:15}") long lockMinutes) {
        this.clock = clock != null ? clock : Clock.systemUTC();
        this.maxFailedAttempts = Math.max(1, maxFailedAttempts);
        this.esperaMaxima = Duration.ofMinutes(Math.max(1L, lockMinutes));
        this.memoriaFalhas = esperaMaxima.compareTo(MEMORIA_FALHAS) > 0 ? esperaMaxima : MEMORIA_FALHAS;
    }

    /** Lança {@link LoginEmEsperaException} se a conta estiver em espera; não conta como tentativa. */
    public void verificarNaoBloqueado(String email) {
        String key = SecurityUtils.normalizeEmail(email);
        if (key == null) {
            return;
        }
        Instant now = Instant.now(clock);
        AttemptState state = attempts.get(key);
        if (state != null && state.isLockedAt(now)) {
            throw emEspera(state, now);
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
        AttemptState[] emEspera = {null};
        attempts.compute(key, (k, existing) -> {
            if (existing != null && existing.isLockedAt(now)) {
                emEspera[0] = existing;
                return existing;
            }
            return proximoEstado(k, existing, now);
        });
        if (emEspera[0] != null) {
            log.warn("[AUTH LOCKOUT] Tentativa recusada para conta em espera: {}", SecurityUtils.maskEmail(key));
            throw emEspera(emEspera[0], now);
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
        int failures = existing == null || existing.isExpired(now, memoriaFalhas) ? 1 : existing.failures + 1;
        if (failures < maxFailedAttempts) {
            return new AttemptState(failures, now, null);
        }
        Duration espera = esperaPara(failures);
        log.warn("[AUTH LOCKOUT] Login em espera de {}s após {} tentativas consecutivas: {}",
                espera.toSeconds(), failures, SecurityUtils.maskEmail(k));
        return new AttemptState(failures, now, now.plus(espera));
    }

    private Duration esperaPara(int failures) {
        int nivel = failures - maxFailedAttempts;
        if (nivel >= ESPERAS_INICIAIS.size()) {
            return esperaMaxima;
        }
        Duration espera = ESPERAS_INICIAIS.get(nivel);
        return espera.compareTo(esperaMaxima) > 0 ? esperaMaxima : espera;
    }

    private static LoginEmEsperaException emEspera(AttemptState state, Instant now) {
        long millis = Duration.between(now, state.lockedUntil).toMillis();
        return new LoginEmEsperaException(Math.max(1L, (millis + 999) / 1000));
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
            // destravar a conta-alvo). Sacrifica só contadores de falha sem bloqueio vigente
            // e, entre eles, primeiro os que nunca chegaram à espera, preservando a progressão.
            evictUnlocked(now, true);
        }
        if (attempts.size() >= MAX_TRACKED_ACCOUNTS) {
            evictUnlocked(now, false);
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
        limparTentativas(email);
    }

    /** Libera a conta na hora: login bem-sucedido ou senha redefinida por link (posse comprovada). */
    public void limparTentativas(String email) {
        String key = SecurityUtils.normalizeEmail(email);
        if (key != null) {
            attempts.remove(key);
        }
    }

    public void resetAll() {
        attempts.clear();
    }

    private void evictExpired(Instant now) {
        attempts.entrySet().removeIf(e -> e.getValue().isExpired(now, memoriaFalhas));
    }

    private void evictUnlocked(Instant now, boolean somenteAbaixoDoLimite) {
        attempts.entrySet().removeIf(e -> !e.getValue().isLockedAt(now)
                && (!somenteAbaixoDoLimite || e.getValue().failures < maxFailedAttempts));
    }

    private record AttemptState(int failures, Instant lastFailureAt, Instant lockedUntil) {
        boolean isExpired(Instant now, Duration memoria) {
            return !isLockedAt(now) && lastFailureAt.plus(memoria).isBefore(now);
        }

        boolean isLockedAt(Instant now) {
            return lockedUntil != null && now.isBefore(lockedUntil);
        }
    }
}
