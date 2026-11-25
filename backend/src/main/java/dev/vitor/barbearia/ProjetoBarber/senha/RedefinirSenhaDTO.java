package dev.vitor.barbearia.ProjetoBarber.senha;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RedefinirSenhaDTO(
        @NotBlank(message = "O link de redefinição é inválido.")
        @Size(max = 128, message = "O link de redefinição é inválido.")
        String token,

        @NotBlank(message = "A nova senha é obrigatória.")
        @Size(min = 8, max = 72, message = "A nova senha deve conter entre 8 e 72 caracteres.")
        String novaSenha
) {}
