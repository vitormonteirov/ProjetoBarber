package dev.vitor.barbearia.ProjetoBarber.gestor;

import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoRepository;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroModel;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroRepository;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GestorDashboardServiceTest {

    @Mock
    private AgendamentoRepository agendamentoRepository;

    @Mock
    private BarbeiroRepository barbeiroRepository;

    @Mock
    private AtendimentoHistoricoRepository historicoRepository;

    @InjectMocks
    private GestorDashboardService gestorDashboardService;

    @Test
    @DisplayName("comissaoCalculada total deve bater exatamente com a soma de porServico[].comissaoCalculada sem divergir em centavos")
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
                new Object[]{1L, 10L, "Corte", 1L, new BigDecimal("10.01"), new BigDecimal("5.01")},
                new Object[]{1L, 11L, "Barba", 1L, new BigDecimal("10.01"), new BigDecimal("5.01")}
        );

        when(barbeiroRepository.findById(1L)).thenReturn(Optional.of(barbeiro));
        when(historicoRepository.totalizarPorBarbeiroEServico(any(), any())).thenReturn(rows);

        LocalDate hoje = LocalDate.now();
        CalculoComissaoBarbeiroDTO resultado = gestorDashboardService.calcularComissaoBarbeiro(1L, hoje, hoje, null);

        BigDecimal somaItens = resultado.porServico().stream()
                .map(CalculoComissaoBarbeiroDTO.ItemComissaoServicoDTO::comissaoCalculada)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(new BigDecimal("20.02"), resultado.totalFaturado());
        assertEquals(new BigDecimal("10.02"), somaItens);
        assertEquals(somaItens, resultado.comissaoCalculada());
        assertEquals(new BigDecimal("10.00"), resultado.liquidoBarbearia());
    }
}
