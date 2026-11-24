-- V14: Controle de concorrência otimista (@Version) na tabela agendamento.

ALTER TABLE agendamento ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
