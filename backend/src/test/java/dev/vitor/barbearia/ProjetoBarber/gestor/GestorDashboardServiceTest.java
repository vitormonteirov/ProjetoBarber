package dev.vitor.barbearia.ProjetoBarber.gestor;

import dev.vitor.barbearia.ProjetoBarber.ProjetoBarberApplication;
import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoRepository;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroModel;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroRepository;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GestorDashboardServiceTest {

    @Mock
    private AgendamentoRepository agendamentoRepository;

    @Mock
    private BarbeiroRepository barbeiroRepository;

    @Mock
    private AtendimentoHistoricoRepository historicoRepository;

    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-06-15T15:00:00Z"), ProjetoBarberApplication.ZONE_BRASILIA);
    private GestorDashboardService gestorDashboardService;

    @BeforeEach
    void setUp() {
        gestorDashboardService = new GestorDashboardService(
                agendamentoRepository, barbeiroRepository, historicoRepository, fixedClock);
    }

    @Test
    @DisplayName("comissaoCalculada total deve bater exatamente com a soma de porServico[].comissaoCalculada filtrando no SQL")
    void comissaoTotalDeveSerIgualASomaPorServico() {
        BarbeiroModel barbeiro = BarbeiroModel.builder()
                .id(1L)
                .nome("Carlos")
                .email("carlos@barber.com")
                .ativo(true)
                .percentualComissao(new BigDecimal("50.00"))
                .build();

        // Cada serviço tem 10.01 * 50% = 5.005 -> 5.01 (HALF_UP).
        // Soma dos itens = 5.01 + 5.01 = 10.02, enquanto (20.02 * 50%) = 10.01 (divergia em 1 centavo antes).
        List<Object[]> rows = List.of(
                new Object[]{10L, "Corte", 1L, new BigDecimal("10.01"), new BigDecimal("5.01")},
                new Object[]{11L, "Barba", 1L, new BigDecimal("10.01"), new BigDecimal("5.01")}
        );

        when(barbeiroRepository.findById(1L)).thenReturn(Optional.of(barbeiro));
        when(historicoRepository.totalizarPorServicoDoBarbeiro(eq(1L), any(), any())).thenReturn(rows);

        LocalDate hoje = LocalDate.of(2026, 6, 15);
        CalculoComissaoBarbeiroDTO resultado = gestorDashboardService.calcularComissaoBarbeiro(1L, hoje, hoje, null);

        BigDecimal somaItens = resultado.porServico().stream()
                .map(CalculoComissaoBarbeiroDTO.ItemComissaoServicoDTO::comissaoCalculada)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(new BigDecimal("20.02"), resultado.totalFaturado());
        assertEquals(new BigDecimal("10.02"), somaItens);
        assertEquals(somaItens, resultado.comissaoCalculada());
        assertEquals(new BigDecimal("10.00"), resultado.liquidoBarbearia());
        verify(historicoRepository).totalizarPorServicoDoBarbeiro(eq(1L), any(), any());
    }

    @Test
    @DisplayName("obterRelatorioPeriodo deve usar Clock injetado para intervalo padrão e agregar caixa diário diretamente no SQL")
    void obterRelatorioPeriodoDeveUsarClockETotalizarPorDiaNoSql() {
        when(agendamentoRepository.countPorPeriodoEStatus(any(), any(), any())).thenReturn(0L);
        when(historicoRepository.totalizarPorFormaPagamento(any(), any())).thenReturn(List.of());
        when(barbeiroRepository.findAll()).thenReturn(List.of());
        when(historicoRepository.totalizarPorBarbeiroEServico(any(), any())).thenReturn(List.of());
        when(historicoRepository.totalizarPorBarbeiro(any(), any())).thenReturn(List.of());
        when(historicoRepository.totalizarPorServico(any(), any())).thenReturn(List.of());
        when(historicoRepository.totalizarPorDia(any(), any())).thenReturn(List.of(
                new Object[]{LocalDate.of(2026, 6, 10), 3L, new BigDecimal("135.00")},
                new Object[]{LocalDate.of(2026, 6, 15), 2L, new BigDecimal("90.00")}
        ));

        RelatorioPeriodoDTO relatorio = gestorDashboardService.obterRelatorioPeriodo(null, null);

        assertEquals(LocalDate.of(2026, 6, 1), relatorio.dataInicio());
        assertEquals(LocalDate.of(2026, 6, 15), relatorio.dataFim());
        assertEquals(2, relatorio.porDia().size());
        assertEquals(new BigDecimal("135.00"), relatorio.porDia().get(0).totalPago());
        assertEquals(3L, relatorio.porDia().get(0).quantidade());
        verify(historicoRepository).totalizarPorDia(
                LocalDate.of(2026, 6, 1).atStartOfDay(),
                LocalDate.of(2026, 6, 16).atStartOfDay());
    }
}
