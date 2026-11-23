-- V12: Registra explicitamente no histórico financeiro se o desconto de fidelidade foi aplicado no atendimento.
ALTER TABLE atendimento_historico
    ADD COLUMN desconto_fidelidade_aplicado BOOLEAN NOT NULL DEFAULT FALSE;
