package dev.vitor.barbearia.ProjetoBarber.config;

import dev.vitor.barbearia.ProjetoBarber.security.TokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DataInitializerFailFastTest {

    private static final String STRONG_JWT = "x8K!9mP2$vL5nQ7@rT0wZ4#yB6&dF1*hJ3^kM8%pR2";
    private static final String STRONG_PROXY_SECRET = "p9R#2vN6!kM4$zQ8@tW1&bH5*cJ7^dL3%fS0_gX9";
    private static final String STRONG_PASS = "StrongProdPass!#2026";
    private static final String PROD_CORS = "https://tenoriosbarber.com.br";

    /** Valida os segredos básicos assumindo proxy secret e CORS de produção fortes. */
    private static void validarBasico(boolean isProd, boolean gestorJaExiste, String datasourceUrl,
                                      String datasourcePassword, String jwtSecret, String gestorEmail, String gestorSenha) {
        DataInitializer.validarConfiguracaoSeguranca(isProd, gestorJaExiste, datasourceUrl, datasourcePassword,
                jwtSecret, gestorEmail, gestorSenha, true, STRONG_PROXY_SECRET, PROD_CORS);
    }

    @Test
    @DisplayName("TokenService deve falhar imediatamente se JWT_SECRET estiver vazio ou curto")
    void tokenServiceDeveRejeitarSecretVazioOuCurto() {
        assertThrows(IllegalStateException.class, () -> new TokenService("", "ProjetoBarber-API", 8));
        assertThrows(IllegalStateException.class, () -> new TokenService("   ", "ProjetoBarber-API", 8));
        assertThrows(IllegalStateException.class, () -> new TokenService("curto-demais-123", "ProjetoBarber-API", 8));
    }

    @Test
    @DisplayName("Perfil prod deve falhar se houver segredo padrão, DB sem senha, URL não-PostgreSQL ou senha fraca")
    void prodDeveFalharComConfiguracoesInseguras() {
        // DATABASE_URL que não seja JDBC PostgreSQL válido em prod
        assertThrows(IllegalStateException.class, () -> validarBasico(
                true, true, "postgresql://localhost:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS));
        assertThrows(IllegalStateException.class, () -> validarBasico(
                true, true, "",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS));

        // DB_PASSWORD vazio ou placeholder conhecido
        assertThrows(IllegalStateException.class, () -> validarBasico(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                "", STRONG_JWT, "gestor@barber.com", STRONG_PASS));
        assertThrows(IllegalStateException.class, () -> validarBasico(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                "ChangeMe_StrongProdPass!2026", STRONG_JWT, "gestor@barber.com", STRONG_PASS));

        // Defaults de banco do perfil dev (públicos no repositório) nunca podem chegar a prod
        for (String senhaDevPublica : new String[]{"postgres", "BarberDev@2026!"}) {
            assertThrows(IllegalStateException.class, () -> validarBasico(
                    true, true, "jdbc:postgresql://postgres:5432/barber_db",
                    senhaDevPublica, STRONG_JWT, "gestor@barber.com", STRONG_PASS));
        }

        // JWT_SECRET de desenvolvimento conhecido deve ser rejeitado (hashes legados cobertos em KNOWN_INSECURE_JWT_SECRET_SHA256)
        assertTrue(DataInitializer.KNOWN_INSECURE_JWT_SECRET_SHA256.size() >= 4);
        assertThrows(IllegalStateException.class, () -> validarBasico(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, "dev-only-local-jwt-secret-change-me-32bytes-minimum",
                "gestor@barber.com", STRONG_PASS));

        // GESTOR_SENHA padrão/fraca
        assertThrows(IllegalStateException.class, () -> validarBasico(
                true, false, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", "gestor123456"));
        assertThrows(IllegalStateException.class, () -> validarBasico(
                true, false, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", "curta1"));

        // Sem gestor pré-existente e sem credenciais iniciais
        assertThrows(IllegalStateException.class, () -> validarBasico(
                true, false, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "", ""));
    }

    @Test
    @DisplayName("Perfil prod deve falhar se INTERNAL_PROXY_SECRET ausente/curto ou CORS_ALLOWED_ORIGINS inseguro")
    void prodDeveExigirProxySecretECorsHttpsEstrito() {
        // INTERNAL_PROXY_SECRET obrigatório em prod mesmo com trustForwardedHeaders=false
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS,
                false, "", PROD_CORS));
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS,
                false, "   ", PROD_CORS));
        // INTERNAL_PROXY_SECRET ausente/curto com trustForwardedHeaders=true
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS,
                true, "", PROD_CORS));
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS,
                true, "curto-demais", PROD_CORS));

        // CORS inseguro: vazio, wildcard, localhost, HTTP cleartext
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS,
                true, STRONG_PROXY_SECRET, ""));
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS,
                true, STRONG_PROXY_SECRET, "*"));
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS,
                true, STRONG_PROXY_SECRET, "https://localhost:3000"));
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS,
                true, STRONG_PROXY_SECRET, "http://tenoriosbarber.com.br"));
    }

    @Test
    @DisplayName("Perfil prod deve rejeitar APP_BASE_URL inseguro (HTTP/localhost/vazio) e CORS com apenas vírgulas")
    void prodDeveRejeitarBaseUrlInseguroECorsApenasVirgulas() {
        // CORS composto apenas por vírgulas/espaços
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS,
                true, STRONG_PROXY_SECRET, " , , ", "https://tenoriosbarber.com.br"));

        // APP_BASE_URL vazio, HTTP cleartext ou localhost/127.0.0.1
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS,
                true, STRONG_PROXY_SECRET, PROD_CORS, ""));
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS,
                true, STRONG_PROXY_SECRET, PROD_CORS, "http://tenoriosbarber.com.br"));
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS,
                true, STRONG_PROXY_SECRET, PROD_CORS, "https://localhost:3000"));
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS,
                true, STRONG_PROXY_SECRET, PROD_CORS, "https://127.0.0.1:3000"));
    }

    @Test
    @DisplayName("Perfil prod deve iniciar normalmente quando todos os segredos, proxy secret, CORS e APP_BASE_URL são fortes")
    void prodDeveAceitarSegredosFortes() {
        assertDoesNotThrow(() -> DataInitializer.validarConfiguracaoSeguranca(
                true, false, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@tenoriosbarber.com", STRONG_PASS,
                true, STRONG_PROXY_SECRET, PROD_CORS, "https://tenoriosbarber.com.br"));
    }
}
