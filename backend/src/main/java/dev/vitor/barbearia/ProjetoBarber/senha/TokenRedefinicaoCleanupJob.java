package dev.vitor.barbearia.ProjetoBarber.senha;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Job periódico de higienização da tabela {@code token_redefinicao_senha}.
 * Remove tokens expirados há mais de 24h e tokens já utilizados há mais de 30 dias,
 * evitando crescimento indefinido da tabela e mantendo a janela mínima de auditoria.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TokenRedefinicaoCleanupJob {

    private final TokenRedefinicaoSenhaRepository tokenRepository;
    private final Clock clock;

    @Scheduled(cron = "0 0 3 * * *", zone = "America/Sao_Paulo")
    @Transactional
    public int limparTokensAntigos() {
        LocalDateTime agora = LocalDateTime.now(clock);
        LocalDateTime limiteExpirado = agora.minusHours(24);
        LocalDateTime limiteUsado = agora.minusDays(30);
        int removidos = tokenRepository.deletarExpiradosOuUsadosAntes(limiteExpirado, limiteUsado);
        if (removidos > 0) {
            log.info("[SENHA CLEANUP] {} token(s) antigo(s) de redefinição removido(s).", removidos);
        }
        return removidos;
    }
}
