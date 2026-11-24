package dev.vitor.barbearia.ProjetoBarber.servico;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ServicoDTO(
    @NotBlank(message = "O nome do serviço é obrigatório.")
    @Size(max = 120, message = "O nome do serviço deve ter no máximo 120 caracteres.")
    String nome,

    @Size(max = 255, message = "A descrição do serviço deve ter no máximo 255 caracteres.")
    String descricao,

    @NotNull(message = "O preço do serviço é obrigatório.")
    @Positive(message = "O preço deve ser maior que zero.")
    @DecimalMax(value = "99999.99", message = "O preço excede o limite máximo permitido.")
    @Digits(integer = 8, fraction = 2, message = "O preço deve ter no máximo 8 dígitos inteiros e 2 casas decimais.")
    BigDecimal preco,

    @NotNull(message = "A duração em minutos é obrigatória.")
    @Min(value = 5, message = "A duração mínima do serviço deve ser de 5 minutos.")
    @Max(value = 480, message = "A duração máxima de um serviço é de 480 minutos.")
    Integer duracaoMinutos
) {}
