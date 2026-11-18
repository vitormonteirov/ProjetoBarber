package dev.vitor.barbearia.ProjetoBarber.config;

import dev.vitor.barbearia.ProjetoBarber.security.TokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DataInitializerFailFastTest {

    private static final String STRONG_JWT = "x8K!9mP2$vL5nQ7@rT0wZ4#yB6&dF1*hJ3^kM8%pR2";
    private static final String STRONG_PASS = "StrongProdPass!#2026";

    @Test
    @DisplayName("TokenService deve falhar imediatamente se JWT_SECRET estiver vazio ou curto")
    void tokenServiceDeveRejeitarSecretVazioOuCurto() {
        assertThrows(IllegalStateException.class, () -> new TokenService("", "ProjetoBarber-API", 8));
        assertThrows(IllegalStateException.class, () -> new TokenService("   ", "ProjetoBarber-API", 8));
        assertThrows(IllegalStateException.class, () -> new TokenService("curto-demais-123", "ProjetoBarber-API", 8));
    }

    @Test
    @DisplayName("Perfil prod deve falhar se houver segredo padrão, DB sem senha, H2 ativo ou senha fraca")
    void prodDeveFalharComConfiguracoesInseguras() {
        // H2 console ativo em prod
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, true, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS));

        // H2 URL em prod
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, false, "jdbc:h2:mem:testdb",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", STRONG_PASS));

        // DB_PASSWORD vazio ou conhecido
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, false, "jdbc:postgresql://postgres:5432/barber_db",
                "", STRONG_JWT, "gestor@barber.com", STRONG_PASS));
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, false, "jdbc:postgresql://postgres:5432/barber_db",
                "ChangeMe_StrongProdPass!2026", STRONG_JWT, "gestor@barber.com", STRONG_PASS));

        // JWT_SECRET conhecido do repositório ou dev
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, false, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, "fQUKXewf8e6NeK8Hx4+YQ4mdJ7OEu5cCSqtLbR6Xm0cIUs8VjvfmajbibVos8/xv",
                "gestor@barber.com", STRONG_PASS));
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, true, false, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, "dev-only-local-jwt-secret-change-me-32bytes-minimum",
                "gestor@barber.com", STRONG_PASS));

        // GESTOR_SENHA padrão/fraca
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, false, false, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", "GestorBarber@2026!"));
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, false, false, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@barber.com", "gestor123456"));

        // Sem gestor pré-existente e sem credenciais iniciais
        assertThrows(IllegalStateException.class, () -> DataInitializer.validarConfiguracaoSeguranca(
                true, false, false, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "", ""));
    }

    @Test
    @DisplayName("Perfil prod deve iniciar normalmente quando todos os segredos são fortes e únicos")
    void prodDeveAceitarSegredosFortes() {
        assertDoesNotThrow(() -> DataInitializer.validarConfiguracaoSeguranca(
                true, false, false, "jdbc:postgresql://postgres:5432/barber_db",
                STRONG_PASS, STRONG_JWT, "gestor@tenoriosbarber.com", STRONG_PASS));
    }
}
