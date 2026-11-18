package dev.vitor.barbearia.ProjetoBarber.config;

import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.Set;

@Configuration
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements CommandLineRunner {

    static final Set<String> KNOWN_INSECURE_JWT_SECRETS = Set.of(
            "fQUKXewf8e6NeK8Hx4+YQ4mdJ7OEu5cCSqtLbR6Xm0cIUs8VjvfmajbibVos8/xv",
            "projeto-barber-secret-key-super-segura-e-forte-para-jwt-token-hmac-sha-256",
            "dev-only-local-jwt-secret-change-me-32bytes-minimum",
            "GereUmaChaveAleatoriaDe384BitsComOpenSSLBase64Aqui=="
    );

    static final Set<String> KNOWN_INSECURE_PASSWORDS = Set.of(
            "GestorBarber@2026!",
            "gestor123456",
            "GestorDev@2026!",
            "SubstituaPelaSenhaForteDoGestor!2026",
            "ChangeMe_StrongProdPass!2026",
            "SubstituaPorUmaSenhaForteDeProducao!2026"
    );

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;

    @Value("${app.gestor.email:}")
    private String gestorEmail;

    @Value("${app.gestor.senha:}")
    private String gestorSenha;

    @Value("${app.gestor.nome:Gestor Principal}")
    private String gestorNome;

    @Value("${spring.h2.console.enabled:false}")
    private boolean h2ConsoleEnabled;

    @Value("${spring.datasource.url:}")
    private String datasourceUrl;

    @Value("${spring.datasource.password:}")
    private String datasourcePassword;

    @Value("${api.security.token.secret:}")
    private String jwtSecret;

    @Override
    public void run(String... args) {
        boolean isProd = environment.acceptsProfiles(Profiles.of("prod"));
        boolean gestorJaExiste = usuarioRepository.existsByRole(Role.ROLE_GESTOR);

        validarConfiguracaoSeguranca(isProd, gestorJaExiste);

        if (gestorEmail != null && !gestorEmail.isBlank()
                && gestorSenha != null && !gestorSenha.isBlank()
                && !usuarioRepository.existsByEmail(gestorEmail)) {
            log.info("Inicializando conta prévia do Gestor.");
            UsuarioModel gestor = UsuarioModel.builder()
                    .nome(gestorNome)
                    .email(gestorEmail)
                    .senha(passwordEncoder.encode(gestorSenha))
                    .role(Role.ROLE_GESTOR)
                    .ativo(true)
                    .build();
            usuarioRepository.save(gestor);
            log.info("Conta do Gestor criada com sucesso!");
        }
    }

    void validarConfiguracaoSeguranca(boolean isProd, boolean gestorJaExiste) {
        validarConfiguracaoSeguranca(
                isProd,
                gestorJaExiste,
                h2ConsoleEnabled,
                datasourceUrl,
                datasourcePassword,
                jwtSecret,
                gestorEmail,
                gestorSenha
        );
    }

    static void validarConfiguracaoSeguranca(
            boolean isProd,
            boolean gestorJaExiste,
            boolean h2ConsoleEnabled,
            String datasourceUrl,
            String datasourcePassword,
            String jwtSecret,
            String gestorEmail,
            String gestorSenha) {

        if (isProd) {
            if (h2ConsoleEnabled) {
                throw new IllegalStateException(
                        "[SECURITY FAIL-FAST] Console H2 (/h2-console) não pode estar habilitado no perfil prod.");
            }
            if (datasourceUrl != null && datasourceUrl.contains("jdbc:h2:")) {
                throw new IllegalStateException(
                        "[SECURITY FAIL-FAST] Banco H2 não é permitido no perfil prod. Configure DATABASE_URL para PostgreSQL.");
            }
            if (datasourcePassword == null || datasourcePassword.isBlank()
                    || KNOWN_INSECURE_PASSWORDS.contains(datasourcePassword)) {
                throw new IllegalStateException(
                        "[SECURITY FAIL-FAST] DB_PASSWORD ausente ou igual a senha padrão insegura no perfil prod.");
            }
            if (jwtSecret == null || jwtSecret.isBlank()
                    || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32
                    || KNOWN_INSECURE_JWT_SECRETS.contains(jwtSecret)) {
                throw new IllegalStateException(
                        "[SECURITY FAIL-FAST] JWT_SECRET ausente, curto (< 32 bytes) ou igual a chave padrão conhecida no perfil prod.");
            }
            if (gestorSenha != null && !gestorSenha.isBlank()
                    && (gestorSenha.length() < 8 || KNOWN_INSECURE_PASSWORDS.contains(gestorSenha))) {
                throw new IllegalStateException(
                        "[SECURITY FAIL-FAST] GESTOR_SENHA fraca (< 8 caracteres) ou igual a senha padrão conhecida no perfil prod.");
            }
            if (!gestorJaExiste && (gestorEmail == null || gestorEmail.isBlank()
                    || gestorSenha == null || gestorSenha.isBlank())) {
                throw new IllegalStateException(
                        "[SECURITY FAIL-FAST] Nenhum Gestor cadastrado e GESTOR_EMAIL/GESTOR_SENHA ausentes no perfil prod.");
            }
            log.info("[SECURITY AUDIT] Verificação estrita de produção concluída sem violações.");
            return;
        }

        boolean alertaDetectado = false;
        if (h2ConsoleEnabled) {
            alertaDetectado = true;
            log.warn("[SECURITY ALERT - DEV] O Console H2 (/h2-console) está HABILITADO. Nunca habilite em produção.");
        }
        if (datasourceUrl != null && datasourceUrl.contains("jdbc:h2:mem:")) {
            alertaDetectado = true;
            log.warn("[SECURITY ALERT - DEV] Banco H2 em memória detectado ({}).", datasourceUrl);
        }
        if (datasourcePassword == null || datasourcePassword.isBlank()) {
            alertaDetectado = true;
            log.warn("[SECURITY ALERT - DEV] Banco de dados sem senha (permitido apenas em dev/test).");
        }
        if (jwtSecret != null && KNOWN_INSECURE_JWT_SECRETS.contains(jwtSecret)) {
            alertaDetectado = true;
            log.warn("[SECURITY ALERT - DEV] Chave JWT de desenvolvimento em uso (proibida em prod).");
        }
        if (gestorSenha != null && KNOWN_INSECURE_PASSWORDS.contains(gestorSenha)) {
            alertaDetectado = true;
            log.warn("[SECURITY ALERT - DEV] Senha de Gestor de desenvolvimento em uso (proibida em prod).");
        }
        if (!alertaDetectado) {
            log.info("[SECURITY AUDIT] Verificação de configuração concluída sem alertas.");
        }
    }
}
