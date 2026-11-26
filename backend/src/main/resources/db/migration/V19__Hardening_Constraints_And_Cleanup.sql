-- V19: Hardening de constraints de integridade, limpeza de índice redundante,
-- suporte a fingerprint de payload na idempotência e índice para expiração de tokens.

-- 1. Remove índice redundante (uq_usuario_email_lower e constraint UNIQUE já cobrem email)
DROP INDEX IF EXISTS idx_usuario_email;

-- 2. Fingerprint SHA-256 do payload associado à Idempotency-Key (detecta reuso com parâmetros diferentes -> 409)
ALTER TABLE agendamento
    ADD COLUMN IF NOT EXISTS idempotency_payload_hash VARCHAR(64);

-- 3. Índice para job agendado de expurgo de tokens expirados/usados
CREATE INDEX IF NOT EXISTS idx_token_redefinicao_expira_em
    ON token_redefinicao_senha (expira_em);

-- 4. Constraints CHECK de domínio no banco (defesa em profundidade)
ALTER TABLE servico
    ADD CONSTRAINT chk_servico_preco_positivo CHECK (preco > 0),
    ADD CONSTRAINT chk_servico_duracao_positiva CHECK (duracao_minutos > 0);

ALTER TABLE barbeiro
    ADD CONSTRAINT chk_barbeiro_comissao_faixa CHECK (percentual_comissao >= 0 AND percentual_comissao <= 100);

ALTER TABLE agendamento
    ADD CONSTRAINT chk_agendamento_preco_nao_negativo CHECK (preco IS NULL OR preco >= 0),
    ADD CONSTRAINT chk_agendamento_intervalo_valido CHECK (data_hora_fim IS NULL OR data_hora_fim > data_hora);

ALTER TABLE bloqueio_agenda
    ADD CONSTRAINT chk_bloqueio_intervalo_valido CHECK (data_hora_fim > data_hora_inicio);

ALTER TABLE atendimento_historico
    ADD CONSTRAINT chk_historico_valor_pago_nao_negativo CHECK (valor_pago >= 0),
    ADD CONSTRAINT chk_historico_valor_comissao_nao_negativo CHECK (valor_comissao >= 0);

ALTER TABLE usuario
    ADD CONSTRAINT chk_usuario_token_version_nao_negativo CHECK (token_version >= 0);
