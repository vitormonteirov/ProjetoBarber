package dev.vitor.barbearia.ProjetoBarber.notificacao;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Envio de e-mails transacionais via SMTP (qualquer provedor: Brevo, Resend, Amazon SES, Gmail Workspace...).
 * Configure com as variáveis SPRING_MAIL_HOST, SPRING_MAIL_PORT, SPRING_MAIL_USERNAME, SPRING_MAIL_PASSWORD
 * e MAIL_FROM. Sem SMTP configurado, o envio é apenas registrado em log (em dev, com o conteúdo, para testes
 * locais; em prod, sem o conteúdo, pois ele pode conter links sensíveis).
 */
@Service
@Slf4j
public class EmailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String smtpHost;
    private final String remetente;
    private final boolean isDev;

    public EmailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${spring.mail.host:}") String smtpHost,
            @Value("${app.mail.from:nao-responda@localhost}") String remetente,
            Environment environment) {
        this.mailSenderProvider = mailSenderProvider;
        this.smtpHost = smtpHost;
        this.remetente = remetente;
        this.isDev = environment.acceptsProfiles(Profiles.of("dev"));
    }

    public boolean isConfigurado() {
        return smtpHost != null && !smtpHost.isBlank() && mailSenderProvider.getIfAvailable() != null;
    }

    /** @return true se o e-mail foi entregue ao servidor SMTP */
    public boolean enviarTexto(String destinatario, String assunto, String corpo) {
        if (!isConfigurado()) {
            if (isDev) {
                log.info("[EMAIL][DEV] SMTP não configurado. E-mail que seria enviado:\nPara: {}\nAssunto: {}\n\n{}",
                        destinatario, assunto, corpo);
            } else {
                log.warn("[EMAIL] SMTP não configurado fora do perfil dev: e-mail \"{}\" NÃO enviado (conteúdo omitido por segurança).",
                        assunto);
            }
            return false;
        }
        try {
            SimpleMailMessage mensagem = new SimpleMailMessage();
            mensagem.setFrom(remetente);
            mensagem.setTo(destinatario);
            mensagem.setSubject(assunto);
            mensagem.setText(corpo);
            mailSenderProvider.getObject().send(mensagem);
            return true;
        } catch (MailException e) {
            io.micrometer.core.instrument.Metrics.counter("barber.email.falhas").increment();
            log.error("[EMAIL] Falha ao enviar e-mail \"{}\": {}", assunto, e.getMessage());
            return false;
        }
    }
}
