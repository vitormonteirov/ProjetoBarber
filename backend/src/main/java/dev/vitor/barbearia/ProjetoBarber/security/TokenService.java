package dev.vitor.barbearia.ProjetoBarber.security;

import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
public class TokenService {

    public static final String CLAIM_TOKEN_VERSION = "tv";
    /** Instante (epoch seconds) do login original; preservado nas renovações via /api/auth/refresh. */
    public static final String CLAIM_AUTH_TIME = "auth_time";
    /** Atributo de request preenchido pelo SecurityFilter com o {@link TokenPayload#authTime()} do token. */
    public static final String REQUEST_ATTR_AUTH_TIME = "dev.vitor.barbearia.ProjetoBarber.security.TokenService.authTime";

    private static final long DEFAULT_MAX_SESSION_DAYS = 14;

    /**
     * @param authTime instante do login original (para tokens legados sem a claim, usa o {@code iat}).
     */
    public record TokenPayload(String email, int tokenVersion, Instant authTime, String jti, Instant expiresAt) {
        public TokenPayload(String email, int tokenVersion, Instant authTime) {
            this(email, tokenVersion, authTime, null, null);
        }
    }

    /** Atributos de request com o jti e a expiração do token atual (usados na rotação do refresh). */
    public static final String REQUEST_ATTR_JTI = "dev.vitor.barbearia.ProjetoBarber.security.TokenService.jti";
    public static final String REQUEST_ATTR_EXPIRES_AT = "dev.vitor.barbearia.ProjetoBarber.security.TokenService.expiresAt";

    private final SecretKey signingKey;
    private final String issuer;
    private final long expirationHours;
    private final long maxSessionDays;
    private final Clock clock;

    public TokenService(String secret, String issuer, long expirationHours) {
        this(secret, issuer, expirationHours, DEFAULT_MAX_SESSION_DAYS, Clock.systemUTC());
    }

    @Autowired
    public TokenService(
            @Value("${api.security.token.secret:}") String secret,
            @Value("${api.security.token.issuer:ProjetoBarber-API}") String issuer,
            @Value("${api.security.token.expiration-hours:8}") long expirationHours,
            @Value("${api.security.token.max-session-days:14}") long maxSessionDays,
            Clock clock) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "JWT_SECRET não configurado! Defina api.security.token.secret / JWT_SECRET antes de iniciar a aplicação.");
        }
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET inválido: a chave deve ter no mínimo 32 bytes (256 bits) para HMAC-SHA256.");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.issuer = issuer;
        this.expirationHours = expirationHours;
        this.maxSessionDays = maxSessionDays > 0 ? maxSessionDays : DEFAULT_MAX_SESSION_DAYS;
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    /** Emite token para um login novo (auth_time = agora). */
    public String gerarToken(UsuarioModel usuario) {
        return gerarToken(usuario, Instant.now(clock));
    }

    /**
     * Emite token preservando o instante do login original (usado na renovação de sessão), para que
     * a sessão não possa ser estendida indefinidamente com refreshes sucessivos.
     */
    public String gerarToken(UsuarioModel usuario, Instant authTime) {
        Instant agora = Instant.now(clock);
        Instant expiracao = agora.plus(expirationHours, ChronoUnit.HOURS);
        Instant authTimeEfetivo = authTime != null ? authTime : agora;

        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .subject(usuario.getEmail())
                .claim("id", usuario.getId())
                .claim("nome", usuario.getNome())
                .claim("role", usuario.getRole().name())
                .claim(CLAIM_TOKEN_VERSION, usuario.getTokenVersionSeguro())
                .claim(CLAIM_AUTH_TIME, authTimeEfetivo.getEpochSecond())
                .issuedAt(Date.from(agora))
                .expiration(Date.from(expiracao))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    public String validarToken(String token) {
        TokenPayload payload = validarTokenComPayload(token);
        return payload != null ? payload.email() : null;
    }

    public TokenPayload validarTokenComPayload(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    // Valida exp/iat com o mesmo Clock injetado usado na emissão (testes determinísticos)
                    .clock(() -> Date.from(Instant.now(clock)))
                    .requireIssuer(issuer)
                    // Tokens emitidos aqui nunca são comprimidos: sem descompressão (CVE-2026-142242)
                    .zip().clear().and()
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            String subject = claims.getSubject();
            if (subject == null || subject.isBlank()) {
                return null;
            }
            Number tv = claims.get(CLAIM_TOKEN_VERSION, Number.class);
            int tokenVersion = tv != null ? tv.intValue() : 0;
            Number authTimeClaim = claims.get(CLAIM_AUTH_TIME, Number.class);
            Instant authTime = authTimeClaim != null
                    ? Instant.ofEpochSecond(authTimeClaim.longValue())
                    : (claims.getIssuedAt() != null ? claims.getIssuedAt().toInstant() : Instant.now(clock));
            Instant expiresAt = claims.getExpiration() != null ? claims.getExpiration().toInstant() : null;
            return new TokenPayload(subject, tokenVersion, authTime, claims.getId(), expiresAt);
        } catch (Exception e) {
            return null;
        }
    }

    /** Indica se a sessão iniciada em {@code authTime} já ultrapassou a idade máxima permitida para renovação. */
    public boolean sessaoExcedeuIdadeMaxima(Instant authTime) {
        if (authTime == null) {
            return true;
        }
        return Instant.now(clock).isAfter(authTime.plus(maxSessionDays, ChronoUnit.DAYS));
    }
}
