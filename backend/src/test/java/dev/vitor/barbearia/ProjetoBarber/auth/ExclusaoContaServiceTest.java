package dev.vitor.barbearia.ProjetoBarber.auth;

import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteModel;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteRepository;

import dev.vitor.barbearia.ProjetoBarber.config.TimeConfig;
import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoModel;
import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoRepository;
import dev.vitor.barbearia.ProjetoBarber.agendamento.StatusAgendamento;
import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoRepository;
import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExclusaoContaServiceTest {

    private static final String EMAIL = "cliente@barber.com";
    private static final String SENHA = "SenhaForte123";

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ClienteRepository clienteRepository;
    @Mock private AgendamentoRepository agendamentoRepository;
    @Mock private AtendimentoHistoricoRepository atendimentoHistoricoRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-07-10T15:00:00Z"), TimeConfig.ZONE_BRASILIA);

    private ExclusaoContaService service;
    private UsuarioModel usuario;
    private ClienteModel cliente;

    @BeforeEach
    void setUp() {
        service = new ExclusaoContaService(usuarioRepository, clienteRepository, agendamentoRepository,
                atendimentoHistoricoRepository, passwordEncoder, fixedClock);
        usuario = UsuarioModel.builder().id(7L).nome("Maria Silva").email(EMAIL)
                .senha(passwordEncoder.encode(SENHA)).role(Role.ROLE_CLIENTE).ativo(true).tokenVersion(3).build();
        cliente = ClienteModel.builder().id(42L).nome("Maria Silva").telefone("11988887777").email(EMAIL).ativo(true).build();
    }

    @Test
    @DisplayName("Autoexclusão deve anonimizar usuário e cliente, limpar notas, anonimizar histórico, cancelar futuros e revogar tokens")
    void deveAnonimizarTudoERevogarSessoes() {
        AgendamentoModel futuro = AgendamentoModel.builder().id(100L).status(StatusAgendamento.AGENDADO)
                .dataHora(LocalDateTime.of(2026, 7, 20, 10, 0)).build();
        when(usuarioRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(usuario));
        when(usuarioRepository.findById(7L)).thenReturn(Optional.of(usuario));
        when(clienteRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(cliente));
        when(clienteRepository.findById(42L)).thenReturn(Optional.of(cliente));
        when(agendamentoRepository.findByClienteIdAndStatusAndDataHoraAfter(
                eq(42L), eq(StatusAgendamento.AGENDADO), any(LocalDateTime.class))).thenReturn(List.of(futuro));

        service.excluirPropriaConta("  CLIENTE@Barber.com ", SENHA);

        verify(agendamentoRepository).limparNotasDoCliente(42L);
        verify(atendimentoHistoricoRepository).anonimizarNomeCliente(42L, ExclusaoContaService.NOME_ANONIMO);
        verify(agendamentoRepository).findByClienteIdAndStatusAndDataHoraAfter(
                42L, StatusAgendamento.AGENDADO, LocalDateTime.now(fixedClock));

        assertEquals(StatusAgendamento.CANCELADO, futuro.getStatus());
        assertEquals(ExclusaoContaService.NOTA_CANCELAMENTO, futuro.getNotaAlteracao());

        assertEquals(ExclusaoContaService.NOME_ANONIMO, cliente.getNome());
        assertNull(cliente.getEmail());
        assertEquals("", cliente.getTelefone());
        assertFalse(cliente.getAtivo());

        assertEquals(ExclusaoContaService.NOME_ANONIMO, usuario.getNome());
        assertTrue(usuario.getEmail().startsWith("excluido-"));
        assertTrue(usuario.getEmail().endsWith(ExclusaoContaService.DOMINIO_ANONIMO));
        assertFalse(usuario.getEmail().contains("cliente"));
        assertFalse(passwordEncoder.matches(SENHA, usuario.getSenha()), "senha antiga não pode mais autenticar");
        assertFalse(usuario.getAtivo());
        assertEquals(4, usuario.getTokenVersion(), "todos os JWTs emitidos devem ser revogados");
    }

    @Test
    @DisplayName("Senha incorreta deve rejeitar a exclusão sem alterar nenhum dado")
    void senhaIncorretaNaoDeveAlterarNada() {
        when(usuarioRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(usuario));

        assertThrows(BusinessRuleException.class, () -> service.excluirPropriaConta(EMAIL, "SenhaErrada999"));

        verifyNoInteractions(agendamentoRepository, atendimentoHistoricoRepository, clienteRepository);
        verify(usuarioRepository, never()).save(any());
        assertEquals("Maria Silva", usuario.getNome());
        assertTrue(usuario.getAtivo());
    }

    @Test
    @DisplayName("Gestor e Barbeiro não podem usar a autoexclusão (contas da equipe são gerenciadas pelo Gestor)")
    void contasDaEquipeNaoPodemSeAutoexcluir() {
        usuario.setRole(Role.ROLE_GESTOR);
        when(usuarioRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(usuario));

        assertThrows(AccessDeniedException.class, () -> service.excluirPropriaConta(EMAIL, SENHA));
        verify(usuarioRepository, never()).save(any());
    }
}
