package dev.vitor.barbearia.ProjetoBarber.fidelidade;

import org.springframework.stereotype.Component;

/**
 * Política centralizada do programa de fidelidade da barbearia.
 * A cada {@value #META_SELOS_FIDELIDADE} atendimentos concluídos, o cliente completa um ciclo de recompensa.
 */
@Component
public class FidelidadePolicy {

    public static final int META_SELOS_FIDELIDADE = 10;

    public boolean isElegivelProximoDesconto(long totalConcluidos) {
        return isElegivelProximoDesconto(totalConcluidos, false);
    }

    public boolean isElegivelProximoDesconto(long totalConcluidos, boolean isNaoUsuario) {
        if (isNaoUsuario || totalConcluidos <= 0) {
            return false;
        }
        int selosNoCiclo = calcularSelosNoCiclo(totalConcluidos);
        return selosNoCiclo == (META_SELOS_FIDELIDADE - 1) || selosNoCiclo == 0;
    }

    public int calcularSelosNoCiclo(long totalConcluidos) {
        if (totalConcluidos <= 0) {
            return 0;
        }
        return (int) (totalConcluidos % META_SELOS_FIDELIDADE);
    }

    public int calcularFaltamParaRecompensa(long totalConcluidos) {
        if (totalConcluidos <= 0) {
            return META_SELOS_FIDELIDADE;
        }
        int selosNoCiclo = calcularSelosNoCiclo(totalConcluidos);
        return selosNoCiclo == 0 ? 0 : (META_SELOS_FIDELIDADE - selosNoCiclo);
    }

    public long calcularRecompensasAcumuladas(long totalConcluidos) {
        if (totalConcluidos <= 0) {
            return 0L;
        }
        return totalConcluidos / META_SELOS_FIDELIDADE;
    }

    public FidelidadeClienteDTO construirResumo(
            Long clienteId,
            String clienteNome,
            long totalConcluidos,
            long totalFaltasNoShow) {
        return new FidelidadeClienteDTO(
                clienteId,
                clienteNome,
                totalConcluidos,
                META_SELOS_FIDELIDADE,
                calcularSelosNoCiclo(totalConcluidos),
                calcularFaltamParaRecompensa(totalConcluidos),
                calcularRecompensasAcumuladas(totalConcluidos),
                isElegivelProximoDesconto(totalConcluidos, false),
                totalFaltasNoShow
        );
    }
}
