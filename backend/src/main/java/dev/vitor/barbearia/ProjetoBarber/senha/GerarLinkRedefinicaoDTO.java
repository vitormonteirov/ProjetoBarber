package dev.vitor.barbearia.ProjetoBarber.senha;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GerarLinkRedefinicaoDTO(
        @NotBlank(message = "O e-mail do usuário é obrigatório.")
        @Email(message = "Formato de e-mail inválido.")
        @Size(max = 180, message = "O e-mail deve ter no máximo 180 caracteres.")
        String email
) {}
