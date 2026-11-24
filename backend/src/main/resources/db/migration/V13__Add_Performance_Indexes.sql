-- V13: Índices críticos de performance para escalar agenda, relatórios e bloqueios sem Full Table Scan.
-- Usa IF NOT EXISTS para compatibilidade idempotente com índices introduzidos na V11.

CREATE INDEX IF NOT EXISTS idx_historico_cliente_id ON atendimento_historico (cliente_id);
CREATE INDEX IF NOT EXISTS idx_agendamento_data_status ON agendamento (data_hora, status);
CREATE INDEX IF NOT EXISTS idx_agendamento_status_data ON agendamento (status, data_hora);
CREATE INDEX IF NOT EXISTS idx_agendamento_servico_id ON agendamento (servico_id);
CREATE INDEX IF NOT EXISTS idx_bloqueio_periodo ON bloqueio_agenda (data_hora_fim, data_hora_inicio);
