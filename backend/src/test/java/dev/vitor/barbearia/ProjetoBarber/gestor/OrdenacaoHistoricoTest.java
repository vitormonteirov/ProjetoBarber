package dev.vitor.barbearia.ProjetoBarber.gestor;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OrdenacaoHistoricoTest {

    private static List<String> props(Pageable p) {
        return p.getSort().stream().map(o -> o.getProperty() + ":" + o.getDirection()).toList();
    }

    @Test
    @DisplayName("Ordenação padrão do histórico desempata por id (paginação estável na exportação CSV)")
    void ordenacaoPadraoDesempataPorId() {
        Pageable p = GestorDashboardService.comOrdenacaoPadrao(PageRequest.of(2, 50));
        assertEquals(List.of("dataHoraAtendimento:DESC", "id:DESC"), props(p));
        assertEquals(2, p.getPageNumber());
        assertEquals(50, p.getPageSize());
    }

    @Test
    @DisplayName("Sort enviado pelo cliente é mantido e recebe o desempate por id")
    void sortDoClienteRecebeDesempate() {
        Pageable p = GestorDashboardService.comOrdenacaoPadrao(
                PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "valorPago")));
        assertEquals(List.of("valorPago:ASC", "id:DESC"), props(p));

        Pageable comId = GestorDashboardService.comOrdenacaoPadrao(
                PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "id")));
        assertEquals(List.of("id:ASC"), props(comId));
    }
}
