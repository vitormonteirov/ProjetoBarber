package dev.vitor.barbearia.ProjetoBarber.cliente;

import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClienteServiceTest {

    @Mock
    private ClienteRepository clienteRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @InjectMocks
    private ClienteService clienteService;

    @Test
    @DisplayName("Deve normalizar e-mail e espaços no cadastro de cliente")
    void deveNormalizarEmailNoCadastro() {
        ClienteDTO dto = new ClienteDTO("  João Silva ", " 11977776666 ", "  JoAo.Silva@Gmail.COM ");

        when(clienteRepository.existsByEmailIgnoreCase("joao.silva@gmail.com")).thenReturn(false);
        when(clienteRepository.save(any(ClienteModel.class))).thenAnswer(inv -> inv.getArgument(0));

        ClienteModel salvo = clienteService.criar(dto);

        assertEquals("João Silva", salvo.getNome());
        assertEquals("11977776666", salvo.getTelefone());
        assertEquals("joao.silva@gmail.com", salvo.getEmail());
    }

    @Test
    @DisplayName("Deve sincronizar nome em UsuarioModel ao atualizar cliente sem alterar o e-mail")
    void deveSincronizarNomeDoUsuarioSemAlterarEmail() {
        ClienteModel existente = ClienteModel.builder()
                .id(1L)
                .nome("João Antigo")
                .email("joao@gmail.com")
                .telefone("11977776666")
                .ativo(true)
                .build();

        UsuarioModel usuario = UsuarioModel.builder()
                .id(20L)
                .nome("João Antigo")
                .email("joao@gmail.com")
                .senha("hash")
                .role(Role.ROLE_CLIENTE)
                .ativo(true)
                .tokenVersion(0)
                .build();

        ClienteDTO dto = new ClienteDTO("João Novo", "11988887777", "JOAO@GMAIL.COM");

        when(clienteRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(clienteRepository.save(any(ClienteModel.class))).thenAnswer(inv -> inv.getArgument(0));
        when(usuarioRepository.findByEmailIgnoreCase("joao@gmail.com")).thenReturn(Optional.of(usuario));
        when(usuarioRepository.save(any(UsuarioModel.class))).thenAnswer(inv -> inv.getArgument(0));

        ClienteModel salvo = clienteService.atualizar(1L, dto, usuario);

        assertEquals("João Novo", salvo.getNome());
        assertEquals("João Novo", usuario.getNome());
        assertEquals(0, usuario.getTokenVersionSeguro(), "Sem troca de e-mail, tokenVersion não deve ser incrementado");
        verify(usuarioRepository).save(usuario);
    }

    @Test
    @DisplayName("bloquearEValidarAtivo trava o cliente e recusa se ele foi desativado (leitura direta do banco)")
    void bloquearEValidarAtivoRecusaClienteDesativado() {
        ClienteModel emMemoria = ClienteModel.builder().id(3L).nome("Ana").ativo(true).build();
        when(clienteRepository.findByIdWithLock(3L)).thenReturn(java.util.Optional.of(emMemoria));
        // A entidade em memória ainda diz "ativo", mas o banco já tem a desativação commitada
        when(clienteRepository.findAtivoById(3L)).thenReturn(java.util.Optional.of(false));

        org.junit.jupiter.api.Assertions.assertThrows(
                dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException.class,
                () -> clienteService.bloquearEValidarAtivo(3L));
        verify(clienteRepository).findByIdWithLock(3L);
    }

    @Test
    @DisplayName("excluir trava o cliente (findByIdWithLock) antes de desativar")
    void excluirTravaCliente() {
        ClienteModel cliente = ClienteModel.builder().id(4L).nome("Bia").ativo(true).build();
        when(clienteRepository.findByIdWithLock(4L)).thenReturn(java.util.Optional.of(cliente));

        clienteService.excluir(4L);

        verify(clienteRepository).findByIdWithLock(4L);
        org.junit.jupiter.api.Assertions.assertFalse(cliente.getAtivo());
    }
}
