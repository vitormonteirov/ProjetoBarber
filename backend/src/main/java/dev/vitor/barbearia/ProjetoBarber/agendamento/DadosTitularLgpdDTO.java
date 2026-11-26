package dev.vitor.barbearia.ProjetoBarber.agendamento;

import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteResponseDTO;
import dev.vitor.barbearia.ProjetoBarber.fidelidade.FidelidadeClienteDTO;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoModel;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Exportação estruturada dos dados pessoais do titular (LGPD art. 18, II e V — acesso e portabilidade).
 *
 * <p>Contém apenas dados DO TITULAR. O histórico usa {@link AtendimentoTitularDTO} — e não o
 * {@code AtendimentoHistoricoResponseDTO} do painel do gestor — para não expor dados internos da
 * barbearia (percentual/valor de comissão do barbeiro) nem dados pessoais de funcionários
 * ({@code concluidoPor}, e-mail de quem deu baixa no caixa).</p>
 */
public record DadosTitularLgpdDTO(
        Instant geradoEm,
        ClienteResponseDTO perfil,
        FidelidadeClienteDTO fidelidade,
        List<AgendamentoResponseDTO> agendamentos,
        List<AtendimentoTitularDTO> historicoAtendimentos
) {

    /** Atendimento concluído, na visão do cliente (sem comissão nem identificação de funcionário). */
    public record AtendimentoTitularDTO(
            LocalDateTime dataHoraAtendimento,
            String barbeiroNome,
            String servicoNome,
            BigDecimal valorTabela,
            BigDecimal valorPago,
            String formaPagamento,
            Boolean descontoFidelidadeAplicado
    ) {
        public static AtendimentoTitularDTO from(AtendimentoHistoricoModel h) {
            return new AtendimentoTitularDTO(
                    h.getDataHoraAtendimento(),
                    h.getBarbeiroNome(),
                    h.getServicoNome(),
                    h.getValorTabela(),
                    h.getValorPago(),
                    h.getFormaPagamento() != null ? h.getFormaPagamento().name() : null,
                    h.getDescontoFidelidadeAplicado());
        }
    }
}
