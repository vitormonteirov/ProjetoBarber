package dev.vitor.barbearia.ProjetoBarber.senha;

import dev.vitor.barbearia.ProjetoBarber.notificacao.EmailService;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Envia o e-mail de redefinição somente após o commit (o link precisa existir no banco) e de forma
 * assíncrona: assim o tempo de resposta do /esqueci-senha é o mesmo com ou sem conta cadastrada.
 * Aplica retentativas com backoff em falhas transitórias de SMTP.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RedefinicaoSenhaEmailListener {

    private static final long[] BACKOFF_MS = {1_000L, 3_000L};

    private final EmailService emailService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRedefinicaoSolicitada(RedefinicaoSenhaSolicitadaEvent event) {
        String corpo = """
                Olá, %s!

                Recebemos um pedido para redefinir a senha da sua conta na Tenório's Barbearia.
                Para criar uma nova senha, acesse o link abaixo (válido por %d minutos e por um único uso):

                %s

                Se não foi você, ignore este e-mail: sua senha atual continua valendo.

                Tenório's Barbearia
                """.formatted(event.nome(), event.validadeMinutos(), event.link());

        String assunto = "Redefinição de senha - Tenório's Barbearia";
        if (!emailService.isConfigurado()) {
            emailService.enviarTexto(event.email(), assunto, corpo);
            return;
        }

        int maxTentativas = BACKOFF_MS.length + 1;
        for (int tentativa = 1; tentativa <= maxTentativas; tentativa++) {
            if (emailService.enviarTexto(event.email(), assunto, corpo)) {
                return;
            }
            if (tentativa < maxTentativas) {
                try {
                    Thread.sleep(BACKOFF_MS[tentativa - 1]);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    log.warn("[EMAIL] Retry de redefinição interrompido para {}.",
                            SecurityUtils.maskEmail(event.email()));
                    return;
                }
            }
        }
        log.error("[EMAIL] Falha definitiva ao enviar e-mail de redefinição após {} tentativas para {}.",
                maxTentativas, SecurityUtils.maskEmail(event.email()));
    }
}
