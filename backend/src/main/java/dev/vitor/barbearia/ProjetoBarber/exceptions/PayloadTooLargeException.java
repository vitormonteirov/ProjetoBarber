package dev.vitor.barbearia.ProjetoBarber.exceptions;

/**
 * Corpo da requisição acima do limite, detectado durante a leitura do stream (ex.: chunked sem
 * Content-Length) pelo {@code RequestSizeLimitFilter}. Fica em {@code exceptions/} para que o
 * {@link GlobalExceptionHandler} a reconheça — mesmo embrulhada em {@code HttpMessageNotReadableException}
 * pelo Jackson — e responda 413, sem que {@code exceptions/} dependa de {@code security/}.
 */
public class PayloadTooLargeException extends RuntimeException {
    public PayloadTooLargeException() {
        super("Request payload exceeded maximum allowed size.");
    }
}
