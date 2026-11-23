package dev.vitor.barbearia.ProjetoBarber.usuario;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import static org.junit.jupiter.api.Assertions.*;

class SecurityUtilsTest {

    @Test
    @DisplayName("Deve identificar corretamente ROLE_GESTOR em UsuarioModel e em UserDetails genérico")
    void deveIdentificarRoleGestorCorretamente() {
        assertFalse(SecurityUtils.isGestor(null));

        UsuarioModel gestor = UsuarioModel.builder()
                .email("gestor@barber.com").senha("x").nome("Gestor").role(Role.ROLE_GESTOR).ativo(true).build();
        UsuarioModel barbeiro = UsuarioModel.builder()
                .email("barbeiro@barber.com").senha("x").nome("Barbeiro").role(Role.ROLE_BARBEIRO).ativo(true).build();
        UsuarioModel cliente = UsuarioModel.builder()
                .email("cliente@barber.com").senha("x").nome("Cliente").role(Role.ROLE_CLIENTE).ativo(true).build();

        assertTrue(SecurityUtils.isGestor(gestor));
        assertTrue(gestor.isGestor());
        assertFalse(SecurityUtils.isGestor(barbeiro));
        assertFalse(SecurityUtils.isGestor(cliente));

        UserDetails mockGestor = User.withUsername("mock@barber.com").password("x").roles("GESTOR").build();
        UserDetails mockCliente = User.withUsername("mockc@barber.com").password("x").roles("CLIENTE").build();
        assertTrue(SecurityUtils.isGestor(mockGestor));
        assertFalse(SecurityUtils.isGestor(mockCliente));
    }

    @Test
    @DisplayName("Deve lançar AccessDeniedException quando UserDetails for nulo")
    void deveExigirUsuarioAutenticado() {
        assertThrows(AccessDeniedException.class, () -> SecurityUtils.requireAuthenticated(null));

        UserDetails user = User.withUsername("a@barber.com").password("x").roles("CLIENTE").build();
        assertSame(user, SecurityUtils.requireAuthenticated(user));
    }
}
