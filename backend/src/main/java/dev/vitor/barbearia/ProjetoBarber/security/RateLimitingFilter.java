package dev.vitor.barbearia.ProjetoBarber.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * Filtro de proteção contra sobrecarga (DoS / Brute-Force / BCrypt CPU Exhaustion).
 * Aplica janelas deslizantes de 1 minuto por IP, diferenciando rotas sensíveis de
 * autenticação (/api/auth/**) das demais rotas da API (/api/**).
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

    private static final long WINDOW_MS = 60_000L;
    private static final int MAX_TRACKED_IPS = 10_000;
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

    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        if (!enabled) {
            filterChain.doFilter(request, response);
            return;
        }

        String uri = request.getRequestURI();
        if (uri == null || !uri.startsWith("/api/")) {
            filterChain.doFilter(request, response);
            return;
        }

        boolean isAuthRoute = uri.startsWith("/api/auth/");
        int limit = isAuthRoute ? authLimitPerMinute : apiLimitPerMinute;
        String bucketType = isAuthRoute ? "AUTH" : "API";
        String clientIp = resolveClientIp(request);
        String key = bucketType + ":" + clientIp;

        long now = System.currentTimeMillis();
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
            log.warn("[RATE LIMIT] Bloqueio 429 para IP {} na rota {} ({}/{} req/min)",
                    clientIp, uri, currentCount, limit);
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);

            String detail = isAuthRoute
                    ? "Muitas tentativas de autenticação em curto período. Aguarde " + retryAfterSeconds + " segundos antes de tentar novamente."
                    : "Limite de requisições excedido para proteção contra sobrecarga. Tente novamente em " + retryAfterSeconds + " segundos.";

            String correlationId = org.slf4j.MDC.get(
                    dev.vitor.barbearia.ProjetoBarber.config.CorrelationIdFilter.MDC_CORRELATION_ID_KEY);
            String corrField = correlationId != null ? ",\"correlationId\":\"" + correlationId + "\"" : "";

            String body = String.format(
                    "{\"type\":\"https://barber.dev/errors/too-many-requests\","
                            + "\"title\":\"Muitas Requisições (Rate Limit)\","
                            + "\"status\":429,"
                            + "\"detail\":\"%s\","
                            + "\"message\":\"%s\","
                            + "\"retryAfterSeconds\":%d,"
                            + "\"timestamp\":\"%s\"%s}",
                    detail, detail, retryAfterSeconds, Instant.now().toString(), corrField);
            response.getWriter().write(body);
            return;
        }

        filterChain.doFilter(request, response);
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

    private static boolean isTrustedProxyIp(String ip) {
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
