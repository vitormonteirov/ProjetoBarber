package dev.vitor.barbearia.ProjetoBarber.fidelidade;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FidelidadePolicyTest {

    private final FidelidadePolicy policy = new FidelidadePolicy();

    @Test
    @DisplayName("Deve calcular corretamente ciclo de 10 selos, faltantes e recompensas acumuladas")
    void deveCalcularCicloERecompensasCorretamente() {
        assertEquals(0, policy.calcularSelosNoCiclo(0L));
        assertEquals(10, policy.calcularFaltamParaRecompensa(0L));
        assertEquals(0L, policy.calcularRecompensasAcumuladas(0L));
        assertFalse(policy.isElegivelProximoDesconto(0L));

        assertEquals(5, policy.calcularSelosNoCiclo(5L));
        assertEquals(5, policy.calcularFaltamParaRecompensa(5L));
        assertEquals(0L, policy.calcularRecompensasAcumuladas(5L));
        assertFalse(policy.isElegivelProximoDesconto(5L));

        // 9º atendimento concluído: o próximo (10º) é elegível ao benefício
        assertEquals(9, policy.calcularSelosNoCiclo(9L));
        assertEquals(1, policy.calcularFaltamParaRecompensa(9L));
        assertEquals(0L, policy.calcularRecompensasAcumuladas(9L));
        assertTrue(policy.isElegivelProximoDesconto(9L));

        // 10º atendimento concluído: completou 1 ciclo (1 recompensa) e inicia o próximo ciclo sem duplicar elegibilidade
        assertEquals(0, policy.calcularSelosNoCiclo(10L));
        assertEquals(10, policy.calcularFaltamParaRecompensa(10L));
        assertEquals(1L, policy.calcularRecompensasAcumuladas(10L));
        assertFalse(policy.isElegivelProximoDesconto(10L));

        // 19º e 20º atendimentos
        assertTrue(policy.isElegivelProximoDesconto(19L));
        assertEquals(1L, policy.calcularRecompensasAcumuladas(19L));
        assertEquals(2L, policy.calcularRecompensasAcumuladas(20L));
        assertEquals(10, policy.calcularFaltamParaRecompensa(20L));
        assertFalse(policy.isElegivelProximoDesconto(20L));
    }

    @Test
    @DisplayName("Clientes avulsos (não usuários) ou contagens negativas nunca são elegíveis")
    void clienteNaoUsuarioNuncaEhElegivel() {
        assertFalse(policy.isElegivelProximoDesconto(9L, true));
        assertFalse(policy.isElegivelProximoDesconto(10L, true));
        assertFalse(policy.isElegivelProximoDesconto(-1L, false));
        assertEquals(0, policy.calcularSelosNoCiclo(-3L));
        assertEquals(10, policy.calcularFaltamParaRecompensa(-3L));
        assertEquals(0L, policy.calcularRecompensasAcumuladas(-3L));
    }

    @Test
    @DisplayName("Deve construir DTO de resumo completo com todas as métricas de fidelidade")
    void deveConstruirResumoCompleto() {
        FidelidadeClienteDTO resumo = policy.construirResumo(42L, "João Silva", 9L, 1L);

        assertEquals(42L, resumo.clienteId());
        assertEquals("João Silva", resumo.clienteNome());
        assertEquals(9L, resumo.totalAtendimentosConcluidos());
        assertEquals(FidelidadePolicy.META_SELOS_FIDELIDADE, resumo.metaSelos());
        assertEquals(9, resumo.selosNoCicloAtual());
        assertEquals(1, resumo.faltamParaRecompensa());
        assertEquals(0L, resumo.recompensasAcumuladas());
        assertTrue(resumo.proximaVisitaComRecompensa());
        assertEquals(1L, resumo.totalFaltasNoShow());
    }
}
