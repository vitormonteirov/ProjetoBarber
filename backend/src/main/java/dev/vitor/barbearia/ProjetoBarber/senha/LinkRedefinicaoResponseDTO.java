package dev.vitor.barbearia.ProjetoBarber.senha;

import java.time.LocalDateTime;

/** Link gerado pelo Gestor para ser enviado ao usuário (ex.: WhatsApp). Exibido uma única vez. */
public record LinkRedefinicaoResponseDTO(String link, String nomeUsuario, LocalDateTime expiraEm) {}
