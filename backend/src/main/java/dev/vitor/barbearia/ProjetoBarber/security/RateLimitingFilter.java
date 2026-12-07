package dev.vitor.barbearia.ProjetoBarber.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * Filtro de proteção contra sobrecarga (DoS / Brute-Force / BCrypt CPU Exhaustion).
 * Aplica janelas deslizantes de 1 minuto por IP, diferenciando as rotas sensíveis
 * que validam credenciais (login, registro, senha, exclusão de conta) das demais rotas da API
 * (/api/**, incluindo /api/auth/refresh e /api/auth/logout). Preflight OPTIONS não é contado.
 *
 * Quando a requisição chega por um proxy reverso confiável (ex.: container Next.js/Nginx em rede
 * privada ou loopback), resolve o IP real do cliente a partir de X-Forwarded-For / X-Real-IP
 * (exigindo também X-Internal-Proxy-Secret quando configurado). Conexões diretas de IPs públicos
 * não podem falsificar X-Forwarded-For.
 */
@Component
@Slf4j
public class RateLimitingFilter extends OncePerRequestFilter {

    public static final String INTERNAL_PROXY_SECRET_HEADER = "X-Internal-Proxy-Secret";
    /** Atributo de requisição com o IP real do cliente já validado por este filtro. */
    public static final String CLIENT_IP_ATTRIBUTE = "barber.clientIp";

    private static final long WINDOW_MS = 60_000L;
    private static final int MAX_TRACKED_IPS = 10_000;
    private static final Set<String> CREDENTIAL_ROUTES = Set.of(
            "/api/auth/login",
            "/api/auth/registrar",
            "/api/auth/esqueci-senha",
            "/api/auth/redefinir-senha",
            "/api/auth/alterar-senha",
            "/api/auth/excluir-conta");
    private static final Pattern IPV4_LITERAL_PATTERN = Pattern.compile(
            "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$");
    private static final Pattern IPV6_SYNTAX_PATTERN = Pattern.compile("^[0-9a-fA-F:]{2,45}$");

    @Value("${app.security.ratelimit.enabled:true}")
    private boolean enabled;

    @Value("${app.security.ratelimit.auth-per-minute:15}")
    private int authLimitPerMinute;

    @Value("${app.security.ratelimit.api-per-minute:120}")
    private int apiLimitPerMinute;

    @Value("${app.security.ratelimit.trust-forwarded-headers:true}")
    private boolean trustForwardedHeaders;

    @Value("${app.security.ratelimit.proxy-secret:}")
    private String proxySecret;

    private final ProblemDetailResponseWriter problemWriter;
    private final java.time.Clock clock;
    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public RateLimitingFilter(ProblemDetailResponseWriter problemWriter, java.time.Clock clock) {
        this.problemWriter = problemWriter != null ? problemWriter : ProblemDetailResponseWriter.createDefault();
        this.clock = clock != null ? clock : java.time.Clock.systemUTC();
    }

    public RateLimitingFilter() {
        this(ProblemDetailResponseWriter.createDefault(), java.time.Clock.systemUTC());
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String uri = request.getRequestURI();
        if (uri == null || !uri.startsWith("/api/")) {
            filterChain.doFilter(request, response);
            return;
        }

        // IP real resolvido uma única vez (com as mesmas regras anti-spoofing) e disponibilizado
        // para outros componentes, como a detecção de reuso de token no /api/auth/refresh.
        String clientIp = resolveClientIp(request);
        request.setAttribute(CLIENT_IP_ATTRIBUTE, clientIp);

        if (!enabled) {
            filterChain.doFilter(request, response);
            return;
        }

        // Preflight CORS não executa lógica de negócio nem BCrypt: não consome cota (vários
        // aparelhos no mesmo Wi-Fi/NAT da barbearia compartilham o mesmo IP público).
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        boolean isAuthRoute = isCredentialRoute(uri);
        int limit = isAuthRoute ? authLimitPerMinute : apiLimitPerMinute;
        String bucketType = isAuthRoute ? "AUTH" : "API";
        String key = bucketType + ":" + clientIp;

        long now = clock.millis();
        if (counters.size() >= MAX_TRACKED_IPS && !counters.containsKey(key)) {
            evictExpiredEntries(now);
            if (counters.size() >= MAX_TRACKED_IPS) {
                evictOverflowEntries();
            }
        }

        WindowCounter counter = counters.compute(key, (k, existing) -> {
            if (existing == null || (now - existing.windowStartMs) >= WINDOW_MS) {
                return new WindowCounter(now, new AtomicInteger(1));
            }
            existing.count.incrementAndGet();
            return existing;
        });

        int currentCount = counter.count.get();
        long retryAfterSeconds = Math.max(1L, (WINDOW_MS - (now - counter.windowStartMs)) / 1000L);

        response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, limit - currentCount)));

        if (currentCount > limit) {
            io.micrometer.core.instrument.Metrics.counter("barber.ratelimit.bloqueios", "escopo", isAuthRoute ? "auth" : "api").increment();
            log.warn("[RATE LIMIT] Bloqueio 429 para IP {} na rota {} ({}/{} req/min)",
                    clientIp, uri, currentCount, limit);
            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));

            String detail = isAuthRoute
                    ? "Muitas tentativas de autenticação em curto período. Aguarde " + retryAfterSeconds + " segundos antes de tentar novamente."
                    : "Limite de requisições excedido para proteção contra sobrecarga. Tente novamente em " + retryAfterSeconds + " segundos.";

            problemWriter.write(
                    response,
                    HttpStatus.TOO_MANY_REQUESTS,
                    "https://barber.dev/errors/too-many-requests",
                    "Muitas Requisições (Rate Limit)",
                    detail,
                    Map.of("retryAfterSeconds", retryAfterSeconds));
            return;
        }

        filterChain.doFilter(request, response);
    }

    /**
     * Rotas que validam credenciais (BCrypt) ou disparam e-mail: alvos de brute force/abuso e,
     * portanto, sujeitas à cota estrita. /api/auth/refresh e /api/auth/logout ficam no balde geral
     * da API: são chamadas automaticamente por sessões já autenticadas (renovação silenciosa) e,
     * contadas aqui, gerariam 429 falsos para clientes e barbeiros atrás do mesmo IP NAT.
     */
    static boolean isCredentialRoute(String uri) {
        return CREDENTIAL_ROUTES.contains(uri.endsWith("/") ? uri.substring(0, uri.length() - 1) : uri);
    }

    public void resetBuckets() {
        counters.clear();
    }

    private void evictExpiredEntries(long now) {
        counters.entrySet().removeIf(e -> (now - e.getValue().windowStartMs) >= WINDOW_MS);
    }

    private void evictOverflowEntries() {
        int toRemove = Math.max(1, MAX_TRACKED_IPS / 10);
        var iterator = counters.entrySet().iterator();
        while (iterator.hasNext() && toRemove > 0) {
            iterator.next();
            iterator.remove();
            toRemove--;
        }
    }

    String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = normalizeIpCandidate(request.getRemoteAddr());
        if (remoteAddr == null) {
            return "unknown";
        }

        if (!shouldTrustForwardedHeaders(request, remoteAddr)) {
            return remoteAddr;
        }

        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isBlank()) {
            List<String> validHops = new ArrayList<>();
            for (String rawHop : xForwardedFor.split(",")) {
                String candidate = normalizeIpCandidate(rawHop);
                if (candidate != null && isValidIpLiteral(candidate)) {
                    validHops.add(candidate);
                }
            }
            if (!validHops.isEmpty()) {
                for (int i = validHops.size() - 1; i >= 0; i--) {
                    String hop = validHops.get(i);
                    if (!isTrustedProxyIp(hop)) {
                        return hop;
                    }
                }
                return validHops.get(0);
            }
        }

        String xRealIp = normalizeIpCandidate(request.getHeader("X-Real-IP"));
        if (xRealIp != null && isValidIpLiteral(xRealIp)) {
            return xRealIp;
        }

        return remoteAddr;
    }

    private boolean shouldTrustForwardedHeaders(HttpServletRequest request, String remoteAddr) {
        if (!trustForwardedHeaders || !isTrustedProxyIp(remoteAddr)) {
            return false;
        }
        if (proxySecret != null && !proxySecret.isBlank()) {
            String headerSecret = request.getHeader(INTERNAL_PROXY_SECRET_HEADER);
            if (headerSecret == null) {
                return false;
            }
            return MessageDigest.isEqual(
                    proxySecret.getBytes(StandardCharsets.UTF_8),
                    headerSecret.getBytes(StandardCharsets.UTF_8));
        }
        return true;
    }

    private static String normalizeIpCandidate(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.startsWith("[") && trimmed.endsWith("]") && trimmed.length() > 2) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        }
        int zoneIdx = trimmed.indexOf('%');
        if (zoneIdx > 0) {
            trimmed = trimmed.substring(0, zoneIdx);
        }
        return trimmed;
    }

    private static boolean isValidIpLiteral(String ip) {
        if (ip == null || ip.isEmpty() || ip.length() > 45) {
            return false;
        }
        if (IPV4_LITERAL_PATTERN.matcher(ip).matches()) {
            return true;
        }
        if (!ip.contains(":") || !IPV6_SYNTAX_PATTERN.matcher(ip).matches()) {
            return false;
        }
        try {
            InetAddress.getByName(ip);
            return true;
        } catch (UnknownHostException e) {
            return false;
        }
    }

    /** Loopback ou rede privada (RFC 1918, link-local, IPv6 ULA). Reutilizado pelo acesso ao /actuator/prometheus. */
    static boolean isTrustedProxyIp(String ip) {
        if (!isValidIpLiteral(ip)) {
            return false;
        }
        try {
            InetAddress address = InetAddress.getByName(ip);
            return address.isLoopbackAddress()
                    || address.isSiteLocalAddress()
                    || address.isLinkLocalAddress()
                    || isIpv6UniqueLocal(address);
        } catch (UnknownHostException e) {
            return false;
        }
    }

    private static boolean isIpv6UniqueLocal(InetAddress address) {
        byte[] bytes = address.getAddress();
        if (bytes.length != 16) {
            return false;
        }
        int firstByte = bytes[0] & 0xFF;
        return (firstByte & 0xFE) == 0xFC;
    }

    private static final class WindowCounter {
        final long windowStartMs;
        final AtomicInteger count;

        WindowCounter(long windowStartMs, AtomicInteger count) {
            this.windowStartMs = windowStartMs;
            this.count = count;
        }
    }
}
