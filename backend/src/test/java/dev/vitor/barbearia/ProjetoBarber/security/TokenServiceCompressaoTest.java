package dev.vitor.barbearia.ProjetoBarber.security;

import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** CVE-2026-142242: o parser não deve descomprimir tokens (não há versão corrigida do JJWT). */
class TokenServiceCompressaoTest {

    private static final String SEGREDO = "segredo-de-teste-com-mais-de-32-bytes-123456";
    private static final String EMISSOR = "ProjetoBarber-API";

    private final SecretKey chave = Keys.hmacShaKeyFor(SEGREDO.getBytes(StandardCharsets.UTF_8));
    private final TokenService tokenService = new TokenService(SEGREDO, EMISSOR, 8);

    @Test
    void deveAceitarTokenSemCompressao() {
        assertEquals("cliente@teste.com", tokenService.validarToken(token().compact()));
    }

    @Test
    void deveRejeitarTokenComprimidoMesmoComAssinaturaValida() {
        assertNull(tokenService.validarToken(token().compressWith(Jwts.ZIP.DEF).compact()));
        assertNull(tokenService.validarToken(token().compressWith(Jwts.ZIP.GZIP).compact()));
    }

    private JwtBuilder token() {
        return Jwts.builder()
                .issuer(EMISSOR)
                .subject("cliente@teste.com")
                .expiration(Date.from(Instant.now().plus(1, ChronoUnit.HOURS)))
                .signWith(chave, Jwts.SIG.HS256);
    }
}
