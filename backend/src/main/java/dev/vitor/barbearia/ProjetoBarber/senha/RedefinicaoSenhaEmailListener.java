package dev.vitor.barbearia.ProjetoBarber.senha;

import dev.vitor.barbearia.ProjetoBarber.notificacao.EmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Envia o e-mail de redefinição somente após o commit (o link precisa existir no banco) e de forma
 * assíncrona: assim o tempo de resposta do /esqueci-senha é o mesmo com ou sem conta cadastrada.
 */
@Component
@RequiredArgsConstructor
public class RedefinicaoSenhaEmailListener {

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
        emailService.enviarTexto(event.email(), "Redefinição de senha - Tenório's Barbearia", corpo);
    }
}
