package dev.vitor.barbearia.ProjetoBarber.security;

import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/**
 * Validação centralizada de política de senhas para contas de usuários:
 * <ul>
 *   <li>Limite máximo de 72 bytes UTF-8 (limite real do BCrypt, evitando truncamento silencioso com acentos/emojis).</li>
 *   <li>Bloqueio de senhas triviais, sequenciais, repetitivas ou amplamente vazadas.</li>
 * </ul>
 */
public final class SenhaPolicyValidator {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_BCRYPT_UTF8_BYTES = 72;

    private static final Set<String> COMMON_WEAK_PASSWORDS = Set.of(
            "12345678", "123456789", "1234567890", "87654321", "01234567", "00000000",
            "11111111", "password", "password1", "password123", "qwerty123", "qwertyui",
            "abcdefgh", "admin123", "admin1234", "barbearia", "barbearia123", "mudar123",
            "trocar123", "1q2w3e4r", "abc12345", "iloveyou", "welcome1", "letmein1"
    );

    private SenhaPolicyValidator() {
    }

    public static void validar(String senha) {
        if (senha == null || senha.length() < MIN_LENGTH) {
            throw new BusinessRuleException("A senha deve ter no mínimo " + MIN_LENGTH + " caracteres.");
        }
        if (senha.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_UTF8_BYTES) {
            throw new BusinessRuleException(
                    "A senha excede o limite técnico de " + MAX_BCRYPT_UTF8_BYTES + " bytes (considere reduzir acentos ou emojis).");
        }
        String normalized = senha.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty() || todosCaracteresIguais(normalized) || COMMON_WEAK_PASSWORDS.contains(normalized)) {
            throw new BusinessRuleException(
                    "A senha escolhida é muito comum ou previsível. Escolha uma senha mais forte.");
        }
    }

    private static boolean todosCaracteresIguais(String value) {
        char first = value.charAt(0);
        for (int i = 1; i < value.length(); i++) {
            if (value.charAt(i) != first) {
                return false;
            }
        }
        return true;
    }
}
