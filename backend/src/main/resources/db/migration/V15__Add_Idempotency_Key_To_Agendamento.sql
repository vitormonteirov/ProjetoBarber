-- Suporte a idempotência em POST /api/agendamentos via cabeçalho Idempotency-Key (retries seguros em redes móveis instáveis)
ALTER TABLE agendamento
    ADD COLUMN idempotency_key VARCHAR(120);

CREATE UNIQUE INDEX idx_agendamento_idempotency_key_unique
    ON agendamento (idempotency_key)
    WHERE idempotency_key IS NOT NULL;
