-- V11: Normalizacao case-insensitive de e-mails (prevencao de colisao IDOR/BOLA),
-- versionamento de token JWT para revogacao imediata, alinhamento de tamanho de coluna
-- de historico e indices criticos de performance.

UPDATE usuario SET email = LOWER(TRIM(email)) WHERE email IS NOT NULL;
UPDATE cliente SET email = LOWER(TRIM(email)) WHERE email IS NOT NULL;
UPDATE barbeiro SET email = LOWER(TRIM(email)) WHERE email IS NOT NULL;

DROP INDEX IF EXISTS idx_barbeiro_email_unique;
DROP INDEX IF EXISTS idx_cliente_email_unique;

CREATE UNIQUE INDEX idx_usuario_email_lower_unique ON usuario (LOWER(email));
CREATE UNIQUE INDEX idx_barbeiro_email_lower_unique ON barbeiro (LOWER(email));
CREATE UNIQUE INDEX idx_cliente_email_lower_unique ON cliente (LOWER(email));

ALTER TABLE usuario ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0;

ALTER TABLE atendimento_historico ALTER COLUMN servico_nome TYPE VARCHAR(500);

CREATE INDEX idx_historico_cliente_id ON atendimento_historico (cliente_id);
CREATE INDEX idx_agendamento_status_data ON agendamento (status, data_hora);
