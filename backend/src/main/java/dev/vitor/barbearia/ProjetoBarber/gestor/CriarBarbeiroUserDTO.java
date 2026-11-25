package dev.vitor.barbearia.ProjetoBarber.gestor;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalTime;

public record CriarBarbeiroUserDTO(
    @NotBlank(message = "O nome é obrigatório.")
    @Size(max = 120, message = "O nome deve ter no máximo 120 caracteres.")
    String nome,

    @NotBlank(message = "O e-mail é obrigatório.")
    @Email(message = "Formato de e-mail inválido.")
    @Size(max = 180, message = "O e-mail deve ter no máximo 180 caracteres.")
    String email,

    @NotBlank(message = "A senha inicial é obrigatória.")
    @Size(min = 8, max = 72, message = "A senha deve conter entre 8 e 72 caracteres.")
    String senha,

    @NotBlank(message = "O telefone é obrigatório.")
    @Size(min = 10, max = 20, message = "O telefone deve ter entre 10 e 20 caracteres.")
    String telefone,

    @DecimalMin(value = "0.00", message = "O percentual de comissão não pode ser menor que 0%.")
    @DecimalMax(value = "100.00", message = "O percentual de comissão não pode ultrapassar 100%.")
    @Digits(integer = 3, fraction = 2, message = "O percentual de comissão deve ter no máximo 2 casas decimais.")
    BigDecimal percentualComissao,

    LocalTime horarioInicioExpediente,
    LocalTime horarioFimExpediente,
    LocalTime horarioInicioPausa,
    LocalTime horarioFimPausa
) {
    public CriarBarbeiroUserDTO(String nome, String email, String senha, String telefone, BigDecimal percentualComissao) {
        this(nome, email, senha, telefone, percentualComissao, null, null, null, null);
    }

    public CriarBarbeiroUserDTO(String nome, String email, String senha, String telefone) {
        this(nome, email, senha, telefone, null, null, null, null, null);
    }
}
