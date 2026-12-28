package dev.vitor.barbearia.ProjetoBarber.exceptions;

import org.springframework.security.authentication.LockedException;

/**
 * Login em espera progressiva após várias tentativas sem sucesso ({@code 429} + {@code Retry-After}).
 * A mensagem é a mesma para e-mails com e sem cadastro, para não revelar quem tem conta.
 */
public class LoginEmEsperaException extends LockedException {

    private final long retryAfterSeconds;

    public LoginEmEsperaException(long retryAfterSeconds) {
        super("Muitas tentativas de login sem sucesso. Aguarde " + descreverEspera(retryAfterSeconds)
                + " para tentar de novo ou use a opção \"Esqueci minha senha\".");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }

    private static String descreverEspera(long segundos) {
        if (segundos < 60) {
            return segundos == 1 ? "1 segundo" : segundos + " segundos";
        }
        long minutos = (segundos + 59) / 60;
        return minutos == 1 ? "1 minuto" : minutos + " minutos";
    }
}
