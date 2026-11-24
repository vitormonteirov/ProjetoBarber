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

    public record TokenPayload(String email, int tokenVersion) {}

    private final SecretKey signingKey;
    private final String issuer;
    private final long expirationHours;
    private final Clock clock;

    public TokenService(String secret, String issuer, long expirationHours) {
        this(secret, issuer, expirationHours, Clock.systemUTC());
    }

    @Autowired
    public TokenService(
            @Value("${api.security.token.secret:}") String secret,
            @Value("${api.security.token.issuer:ProjetoBarber-API}") String issuer,
            @Value("${api.security.token.expiration-hours:8}") long expirationHours,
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
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    public String gerarToken(UsuarioModel usuario) {
        Instant agora = Instant.now(clock);
        Instant expiracao = agora.plus(expirationHours, ChronoUnit.HOURS);

        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .subject(usuario.getEmail())
                .claim("id", usuario.getId())
                .claim("nome", usuario.getNome())
                .claim("role", usuario.getRole().name())
                .claim(CLAIM_TOKEN_VERSION, usuario.getTokenVersionSeguro())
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
                    .requireIssuer(issuer)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            String subject = claims.getSubject();
            if (subject == null || subject.isBlank()) {
                return null;
            }
            Number tv = claims.get(CLAIM_TOKEN_VERSION, Number.class);
            int tokenVersion = tv != null ? tv.intValue() : 0;
            return new TokenPayload(subject, tokenVersion);
        } catch (Exception e) {
            return null;
        }
    }
}
