package dev.vitor.barbearia.ProjetoBarber.exceptions;

/**
 * Exceção de domínio mapeada para HTTP 409 Conflict (RFC 7807 ProblemDetail).
 * Utilizada para conflitos semânticos de unicidade, agenda/horário ocupado ou transição inválida de estado.
 */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
