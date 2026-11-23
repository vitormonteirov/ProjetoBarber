package dev.vitor.barbearia.ProjetoBarber.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginDTO(
    @NotBlank(message = "O e-mail é obrigatório.")
    @Email(message = "Formato de e-mail inválido.")
    @Size(max = 180, message = "O e-mail deve ter no máximo 180 caracteres.")
    String email,

    @NotBlank(message = "A senha é obrigatória.")
    @Size(max = 72, message = "A senha deve conter no máximo 72 caracteres.")
    String senha
) {}
