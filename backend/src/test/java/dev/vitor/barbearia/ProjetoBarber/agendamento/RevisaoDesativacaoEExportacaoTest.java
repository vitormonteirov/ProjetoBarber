package dev.vitor.barbearia.ProjetoBarber.agendamento;

import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroDesativadoEvent;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroModel;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroRepository;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroService;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteModel;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoModel;
import dev.vitor.barbearia.ProjetoBarber.historico.FormaPagamento;
import dev.vitor.barbearia.ProjetoBarber.notificacao.AgendamentoCanceladoResumo;
import dev.vitor.barbearia.ProjetoBarber.notificacao.DesativacaoResultadoDTO;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Correções da revisão: exportação LGPD sem dados de terceiros e retorno da desativação em cascata. */
class RevisaoDesativacaoEExportacaoTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-15T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));

    @Test
    @DisplayName("Exportação LGPD do titular não expõe comissão do barbeiro nem e-mail de quem concluiu")
    void exportacaoLgpdNaoExpoeDadosDeTerceiros() {
        Set<String> campos = Arrays.stream(DadosTitularLgpdDTO.AtendimentoTitularDTO.class.getRecordComponents())
                .map(RecordComponent::getName)
                .collect(Collectors.toSet());
        assertFalse(campos.contains("percentualComissao"));
        assertFalse(campos.contains("valorComissao"));
        assertFalse(campos.contains("concluidoPor"));
        assertFalse(campos.contains("barbeiroId"));

        AtendimentoHistoricoModel h = AtendimentoHistoricoModel.builder()
                .dataHoraAtendimento(LocalDateTime.of(2026, 6, 1, 10, 0))
                .barbeiroNome("Carlos").servicoNome("Corte + Barba")
                .valorTabela(new BigDecimal("70.00")).valorPago(new BigDecimal("63.00"))
                .formaPagamento(FormaPagamento.PIX)
                .percentualComissao(new BigDecimal("50.00")).valorComissao(new BigDecimal("31.50"))
                .descontoFidelidadeAplicado(true).concluidoPor("barbeiro@barber.com")
                .build();
        var dto = DadosTitularLgpdDTO.AtendimentoTitularDTO.from(h);
        assertEquals("Carlos", dto.barbeiroNome());
        assertEquals(new BigDecimal("63.00"), dto.valorPago());
        assertEquals("PIX", dto.formaPagamento());
        assertTrue(dto.descontoFidelidadeAplicado());
        assertFalse(dto.toString().contains("barbeiro@barber.com"));
    }

    @Test
    @DisplayName("Listener devolve no evento o resumo dos agendamentos cancelados (cadastrado e avulso)")
    void listenerPreencheResumoDosCancelados() {
        AgendamentoRepository repo = mock(AgendamentoRepository.class);
        DesativacaoAgendamentoListener listener = new DesativacaoAgendamentoListener(repo, CLOCK);

        BarbeiroModel barbeiro = BarbeiroModel.builder().id(5L).nome("Carlos").build();
        ClienteModel cliente = ClienteModel.builder().id(9L).nome("João").telefone("81999990000").build();

        AgendamentoModel cadastrado = AgendamentoModel.builder()
                .id(1L).barbeiro(barbeiro).cliente(cliente)
                .dataHora(LocalDateTime.of(2026, 6, 20, 15, 0)).status(StatusAgendamento.AGENDADO).build();
        AgendamentoModel avulso = AgendamentoModel.builder()
                .id(2L).barbeiro(barbeiro).nomeNaoUsuario("Pedro Balcão").telefoneNaoUsuario("81988887777")
                .dataHora(LocalDateTime.of(2026, 6, 21, 9, 30)).status(StatusAgendamento.AGENDADO).build();
        when(repo.findByBarbeiroIdAndStatusAndDataHoraAfter(eq(5L), eq(StatusAgendamento.AGENDADO), any()))
                .thenReturn(List.of(cadastrado, avulso));

        BarbeiroDesativadoEvent evento = new BarbeiroDesativadoEvent(5L, "Carlos");
        listener.onBarbeiroDesativado(evento);

        assertEquals(2, evento.cancelados().size());
        AgendamentoCanceladoResumo r1 = evento.cancelados().get(0);
        assertEquals(1L, r1.agendamentoId());
        assertEquals("João", r1.clienteNome());
        assertEquals("81999990000", r1.clienteTelefone());
        assertEquals("Carlos", r1.barbeiroNome());
        AgendamentoCanceladoResumo r2 = evento.cancelados().get(1);
        assertEquals("Pedro Balcão", r2.clienteNome());
        assertEquals("81988887777", r2.clienteTelefone());
    }

    @Test
    @DisplayName("BarbeiroService.excluir retorna ao Gestor a lista preenchida pelo listener síncrono")
    void excluirBarbeiroRetornaCancelados() {
        BarbeiroRepository barbeiroRepo = mock(BarbeiroRepository.class);
        UsuarioRepository usuarioRepo = mock(UsuarioRepository.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        BarbeiroModel barbeiro = BarbeiroModel.builder().id(5L).nome("Carlos").ativo(true).build();
        when(barbeiroRepo.findByIdWithLock(5L)).thenReturn(Optional.of(barbeiro));

        // Simula o listener síncrono do Spring adicionando um cancelado ao evento publicado
        doAnswer(inv -> {
            BarbeiroDesativadoEvent ev = inv.getArgument(0);
            ev.cancelados().add(new AgendamentoCanceladoResumo(
                    1L, LocalDateTime.of(2026, 6, 20, 15, 0), "Carlos", "João", "81999990000"));
            return null;
        }).when(publisher).publishEvent(any(BarbeiroDesativadoEvent.class));

        DesativacaoResultadoDTO resultado = new BarbeiroService(barbeiroRepo, usuarioRepo, publisher).excluir(5L);

        assertFalse(barbeiro.getAtivo());
        assertEquals(1, resultado.agendamentosCancelados());
        assertEquals("João", resultado.agendamentos().get(0).clienteNome());
    }
}
