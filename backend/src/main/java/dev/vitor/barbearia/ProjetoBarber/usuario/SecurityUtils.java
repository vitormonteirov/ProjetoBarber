package dev.vitor.barbearia.ProjetoBarber.usuario;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Utilitário centralizado para inspeção de contexto e papéis do usuário autenticado
 * sem duplicar checagens de {@code getAuthorities()} nos controllers/services.
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static boolean isGestor(UserDetails userDetails) {
        return hasRole(userDetails, Role.ROLE_GESTOR);
    }

    public static boolean isBarbeiro(UserDetails userDetails) {
        return hasRole(userDetails, Role.ROLE_BARBEIRO);
    }

    public static boolean isBarbeiroOuGestor(UserDetails userDetails) {
        return isGestor(userDetails) || isBarbeiro(userDetails);
    }

    private static boolean hasRole(UserDetails userDetails, Role role) {
        if (userDetails == null) {
            return false;
        }
        if (userDetails instanceof UsuarioModel usuario) {
            return usuario.getRole() == role;
        }
        return userDetails.getAuthorities().stream()
                .anyMatch(authority -> role.name().equals(authority.getAuthority()));
    }

    public static UserDetails requireAuthenticated(UserDetails userDetails) {
        if (userDetails == null) {
            throw new AccessDeniedException("Usuário não autenticado.");
        }
        return userDetails;
    }

    /**
     * Normaliza e-mails em minúsculas e sem espaços nas extremidades para evitar
     * colisões case-sensitive entre índices únicos e comparações de titularidade.
     */
    public static String normalizeEmail(String email) {
        if (email == null) {
            return null;
        }
        String trimmed = email.trim();
        return trimmed.isEmpty() ? null : trimmed.toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * Mascara um e-mail para logs de segurança/auditoria sem expor PII completo.
     */
    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return "[vazio]";
        }
        String trimmed = email.trim();
        int atIndex = trimmed.indexOf('@');
        if (atIndex <= 1) {
            return "***" + (atIndex >= 0 ? trimmed.substring(atIndex) : "");
        }
        return trimmed.substring(0, 2) + "***" + trimmed.substring(atIndex);
    }
}
