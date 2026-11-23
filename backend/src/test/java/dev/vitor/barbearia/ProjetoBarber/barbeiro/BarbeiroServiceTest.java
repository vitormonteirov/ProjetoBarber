package dev.vitor.barbearia.ProjetoBarber.barbeiro;

import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BarbeiroServiceTest {

    @Mock
    private BarbeiroRepository barbeiroRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @InjectMocks
    private BarbeiroService barbeiroService;

    @Test
    @DisplayName("Deve permitir cadastrar barbeiro sem pausa (null/null) sem forçar 12:00-13:00 e normalizando e-mail")
    void devePermitirCriarBarbeiroSemPausaENormalizarEmail() {
        BarbeiroDTO dto = new BarbeiroDTO(
                "  Carlos Tenório ",
                "  Carlos.Barber@Gmail.COM ",
                " 11999998888 ",
                LocalTime.of(8, 0),
                LocalTime.of(19, 0),
                null,
                null
        );

        when(barbeiroRepository.existsByEmailIgnoreCase("carlos.barber@gmail.com")).thenReturn(false);
        when(barbeiroRepository.save(any(BarbeiroModel.class))).thenAnswer(inv -> {
            BarbeiroModel m = inv.getArgument(0);
            m.aplicarPadroes();
            return m;
        });

        BarbeiroModel salvo = barbeiroService.criar(dto);

        assertEquals("Carlos Tenório", salvo.getNome());
        assertEquals("carlos.barber@gmail.com", salvo.getEmail());
        assertEquals("11999998888", salvo.getTelefone());
        assertNull(salvo.getHorarioInicioPausa(), "Pausa nula intencional não deve ser sobrescrita");
        assertNull(salvo.getHorarioFimPausa(), "Pausa nula intencional não deve ser sobrescrita");
    }

    @Test
    @DisplayName("Deve sincronizar nome em UsuarioModel mesmo quando apenas o nome for alterado sem trocar o e-mail")
    void deveSincronizarNomeDoUsuarioQuandoEmailNaoMuda() {
        BarbeiroModel existente = BarbeiroModel.builder()
                .id(1L)
                .nome("Carlos Antigo")
                .email("carlos@barber.com")
                .telefone("11999998888")
                .ativo(true)
                .build();

        UsuarioModel usuario = UsuarioModel.builder()
                .id(10L)
                .nome("Carlos Antigo")
                .email("carlos@barber.com")
                .senha("hash")
                .role(Role.ROLE_BARBEIRO)
                .ativo(true)
                .tokenVersion(0)
                .build();

        BarbeiroDTO dto = new BarbeiroDTO(
                "Carlos Atualizado",
                "CARLOS@barber.com",
                "11988887777",
                LocalTime.of(8, 0),
                LocalTime.of(19, 0),
                null,
                null
        );

        when(barbeiroRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(barbeiroRepository.save(any(BarbeiroModel.class))).thenAnswer(inv -> inv.getArgument(0));
        when(usuarioRepository.findByEmailIgnoreCase("carlos@barber.com")).thenReturn(Optional.of(usuario));
        when(usuarioRepository.save(any(UsuarioModel.class))).thenAnswer(inv -> inv.getArgument(0));

        BarbeiroModel salvo = barbeiroService.atualizar(1L, dto);

        assertEquals("Carlos Atualizado", salvo.getNome());
        assertEquals("Carlos Atualizado", usuario.getNome());
        assertEquals(0, usuario.getTokenVersionSeguro(), "Sem troca de e-mail, tokenVersion não deve ser incrementado");
        verify(usuarioRepository).save(usuario);
    }
}
