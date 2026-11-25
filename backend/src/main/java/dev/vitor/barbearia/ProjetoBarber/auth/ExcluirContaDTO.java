package dev.vitor.barbearia.ProjetoBarber.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Confirmação de autoexclusão de conta: exige a senha atual (reautenticação). */
public record ExcluirContaDTO(
        @NotBlank(message = "Informe sua senha para confirmar a exclusão da conta.")
        @Size(max = 72, message = "A senha deve conter no máximo 72 caracteres.")
        String senha
) {}
