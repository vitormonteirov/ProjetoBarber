package dev.vitor.barbearia.ProjetoBarber.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AlterarSenhaDTO(
        @NotBlank(message = "A senha atual é obrigatória.")
        @Size(max = 72, message = "A senha atual deve conter no máximo 72 caracteres.")
        String senhaAtual,

        @NotBlank(message = "A nova senha é obrigatória.")
        @Size(min = 8, max = 72, message = "A nova senha deve conter entre 8 e 72 caracteres.")
        String novaSenha
) {}
