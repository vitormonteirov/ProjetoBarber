package dev.vitor.barbearia.ProjetoBarber.exceptions;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validador de allowlist para critérios {@code ?sort=} em endpoints paginados.
 * Evita erros 500 por propriedades inexistentes e impede ordenação por campos sensíveis ou internos
 * (ex.: {@code senha}, {@code email} em rotas públicas).
 */
public final class PageableSortValidator {

    private static final int MAX_SORT_ORDERS = 3;

    private PageableSortValidator() {
    }

    public static void validate(Pageable pageable, Set<String> allowedProperties) {
        if (pageable == null || pageable.getSort().isUnsorted()) {
            return;
        }
        int count = 0;
        for (Sort.Order order : pageable.getSort()) {
            count++;
            if (count > MAX_SORT_ORDERS) {
                throw new BusinessRuleException(
                        "Número máximo de critérios de ordenação excedido (máx. " + MAX_SORT_ORDERS + ").");
            }
            String property = order.getProperty();
            if (property == null || !allowedProperties.contains(property)) {
                String permitidos = allowedProperties.stream().sorted().collect(Collectors.joining(", "));
                throw new BusinessRuleException(
                        "Campo de ordenação inválido ou não permitido: '" + property
                                + "'. Campos permitidos: " + permitidos + ".");
            }
        }
    }
}
