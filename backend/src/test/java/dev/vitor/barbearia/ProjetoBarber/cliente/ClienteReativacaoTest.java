package dev.vitor.barbearia.ProjetoBarber.cliente;

import dev.vitor.barbearia.ProjetoBarber.exceptions.ConflictException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException;
import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ClienteReativacaoTest {

    private ClienteRepository clienteRepository;
    private UsuarioRepository usuarioRepository;
    private ClienteService service;

    @BeforeEach
    void setUp() {
        clienteRepository = mock(ClienteRepository.class);
        usuarioRepository = mock(UsuarioRepository.class);
        when(clienteRepository.save(any(ClienteModel.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new ClienteService(clienteRepository, usuarioRepository);
    }

    @Test
    @DisplayName("Reativa cliente e conta de acesso sem desfazer a revogação das sessões antigas")
    void reativaClienteEUsuario() {
        ClienteModel cliente = ClienteModel.builder().id(9L).nome("João").email("joao@ex.com").ativo(false).build();
        UsuarioModel usuario = UsuarioModel.builder().id(3L).email("joao@ex.com")
                .role(Role.ROLE_CLIENTE).ativo(false).tokenVersion(4).build();
        when(clienteRepository.findById(9L)).thenReturn(Optional.of(cliente));
        when(usuarioRepository.findByEmailIgnoreCase("joao@ex.com")).thenReturn(Optional.of(usuario));

        ClienteModel reativado = service.reativar(9L);

        assertTrue(reativado.getAtivo());
        assertTrue(usuario.getAtivo());
        assertEquals(4, usuario.getTokenVersionSeguro(), "tokenVersion não volta: sessões antigas seguem revogadas");
        verify(usuarioRepository).save(usuario);
    }

    @Test
    @DisplayName("Recusa reativar cadastro anonimizado por autoexclusão LGPD (e-mail nulo)")
    void recusaCadastroAnonimizado() {
        ClienteModel anonimizado = ClienteModel.builder().id(9L).nome("Cliente removido").email(null).ativo(false).build();
        when(clienteRepository.findById(9L)).thenReturn(Optional.of(anonimizado));

        ConflictException ex = assertThrows(ConflictException.class, () -> service.reativar(9L));
        assertTrue(ex.getMessage().contains("LGPD"));
        assertFalse(anonimizado.getAtivo());
        verify(clienteRepository, never()).save(any());
        verifyNoInteractions(usuarioRepository);
    }

    @Test
    @DisplayName("Recusa reativar cliente já ativo (409) e cliente inexistente (404)")
    void recusaJaAtivoEInexistente() {
        ClienteModel ativo = ClienteModel.builder().id(9L).nome("João").email("joao@ex.com").ativo(true).build();
        when(clienteRepository.findById(9L)).thenReturn(Optional.of(ativo));
        when(clienteRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ConflictException.class, () -> service.reativar(9L));
        assertThrows(ResourceNotFoundException.class, () -> service.reativar(99L));
    }

    @Test
    @DisplayName("Não reativa conta de equipe que porventura use o mesmo e-mail")
    void naoReativaContaDeOutroPapel() {
        ClienteModel cliente = ClienteModel.builder().id(9L).nome("João").email("joao@ex.com").ativo(false).build();
        UsuarioModel barbeiro = UsuarioModel.builder().id(3L).email("joao@ex.com")
                .role(Role.ROLE_BARBEIRO).ativo(false).tokenVersion(1).build();
        when(clienteRepository.findById(9L)).thenReturn(Optional.of(cliente));
        when(usuarioRepository.findByEmailIgnoreCase("joao@ex.com")).thenReturn(Optional.of(barbeiro));

        service.reativar(9L);

        assertFalse(barbeiro.getAtivo());
        verify(usuarioRepository, never()).save(any());
    }
}
