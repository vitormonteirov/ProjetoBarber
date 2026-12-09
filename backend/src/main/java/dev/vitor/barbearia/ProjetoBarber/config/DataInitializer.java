package dev.vitor.barbearia.ProjetoBarber.config;

import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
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
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;

@Configuration
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements CommandLineRunner {

    /**
     * Hashes SHA-256 de segredos JWT legados/padrão que nunca devem ser usados em produção.
     * Armazenados apenas como digest para evitar manutenção de segredos em texto claro no código.
     */
    static final Set<String> KNOWN_INSECURE_JWT_SECRET_SHA256 = Set.of(
            "5911442068028fce26fcba421c55c04153c11de428d3869c57eacd54c6295b79",
            "f9a9ff4ae7044b7e2d0b00cabc0b890cd09c7162b904cff56e9818ae80ece498",
            "f5a183adc7d3722d34e1cc5aa50e9299a5a17639bb400a86bc8e68529457bbe6",
            "f762381322dcaebc74f09d1f48f2278ea8d2011c91ea79d84dc63281b5af8812"
    );

    /**
     * Hashes SHA-256 de senhas padrão/placeholder conhecidas que nunca devem ser usadas em produção.
     */
    static final Set<String> KNOWN_INSECURE_PASSWORD_SHA256 = Set.of(
            "fbcaa50da4fde00977f7d02016d9f052de0a9e21f33e13cc8ce82528a6adeef9",
            "c53ac857455e5fa152da4b0c30ec40144e6279e02d982ab8e61fd80c7d4e1737",
            "d1425b8f230f324064d0f670fd8135ae2b8fa7c0216790597d98f7d8986d0438",
            "3c0cb05ca65101881928300845a7ff942d0938518613bc1b7716cdc949b4dac3",
            "718d9a240900caccb43cdaf4cc60d2e2e796f44428dc6fccb8979efb718bec69",
            "3e584af78e1a6a4846beff7b850b7e06920d63920de571b70c5c2f4ff077c99e",
            // Defaults de banco do perfil dev / docker-compose.local-db.yml (públicos no repositório)
            "a942b37ccfaf5a813b1432caa209a43b9d144e47ad0de1549c289c253e556cd5",
            "e8269e0dba63c415a6601b105b9bd5eb4cb4401d334e3be3c25a1ba56e7eca69"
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

    @Value("${spring.datasource.url:}")
    private String datasourceUrl;

    @Value("${spring.datasource.password:}")
    private String datasourcePassword;

    @Value("${api.security.token.secret:}")
    private String jwtSecret;

    @Value("${app.security.ratelimit.trust-forwarded-headers:true}")
    private boolean trustForwardedHeaders;

    @Value("${app.security.ratelimit.proxy-secret:}")
    private String internalProxySecret;

    @Value("${app.cors.allowed-origins:}")
    private String corsAllowedOrigins;

    @Value("${app.frontend.base-url:http://localhost:3000}")
    private String frontendBaseUrl;

    @Override
    public void run(String... args) {
        boolean isProd = environment.acceptsProfiles(Profiles.of("prod"));
        boolean gestorJaExiste = usuarioRepository.existsByRole(Role.ROLE_GESTOR);

        validarConfiguracaoSeguranca(isProd, gestorJaExiste);

        String emailNormalizado = SecurityUtils.normalizeEmail(gestorEmail);
        if (emailNormalizado != null
                && gestorSenha != null && !gestorSenha.isBlank()
                && !usuarioRepository.existsByEmailIgnoreCase(emailNormalizado)) {
            log.info("Inicializando conta prévia do Gestor.");
            UsuarioModel gestor = UsuarioModel.builder()
                    .nome(gestorNome)
                    .email(emailNormalizado)
                    .senha(passwordEncoder.encode(gestorSenha))
                    .role(Role.ROLE_GESTOR)
                    .ativo(true)
                    .tokenVersion(0)
                    .build();
            usuarioRepository.save(gestor);
            log.info("Conta do Gestor criada com sucesso!");
        }
    }

    void validarConfiguracaoSeguranca(boolean isProd, boolean gestorJaExiste) {
        validarConfiguracaoSeguranca(
                isProd,
                gestorJaExiste,
                datasourceUrl,
                datasourcePassword,
                jwtSecret,
                gestorEmail,
                gestorSenha,
                trustForwardedHeaders,
                internalProxySecret,
                corsAllowedOrigins,
                frontendBaseUrl
        );
    }

    static void validarConfiguracaoSeguranca(
            boolean isProd,
            boolean gestorJaExiste,
            String datasourceUrl,
            String datasourcePassword,
            String jwtSecret,
            String gestorEmail,
            String gestorSenha,
            boolean trustForwardedHeaders,
            String internalProxySecret,
            String corsAllowedOrigins) {
        validarConfiguracaoSeguranca(
                isProd, gestorJaExiste, datasourceUrl, datasourcePassword, jwtSecret,
                gestorEmail, gestorSenha, trustForwardedHeaders, internalProxySecret,
                corsAllowedOrigins, "https://tenoriosbarber.com.br");
    }

    static void validarConfiguracaoSeguranca(
            boolean isProd,
            boolean gestorJaExiste,
            String datasourceUrl,
            String datasourcePassword,
            String jwtSecret,
            String gestorEmail,
            String gestorSenha,
            boolean trustForwardedHeaders,
            String internalProxySecret,
            String corsAllowedOrigins,
            String frontendBaseUrl) {

        if (isProd) {
            if (datasourceUrl == null || !datasourceUrl.startsWith("jdbc:postgresql:")) {
                throw new IllegalStateException(
                        "[SECURITY FAIL-FAST] DATABASE_URL inválida no perfil prod. Configure uma URL PostgreSQL (jdbc:postgresql://...).");
            }
            if (datasourcePassword == null || datasourcePassword.isBlank()
                    || isKnownInsecurePassword(datasourcePassword)) {
                throw new IllegalStateException(
                        "[SECURITY FAIL-FAST] DB_PASSWORD ausente ou igual a senha padrão insegura no perfil prod.");
            }
            if (jwtSecret == null || jwtSecret.isBlank()
                    || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32
                    || isKnownInsecureJwtSecret(jwtSecret)) {
                throw new IllegalStateException(
                        "[SECURITY FAIL-FAST] JWT_SECRET ausente, curto (< 32 bytes) ou igual a chave padrão conhecida no perfil prod.");
            }
            if (gestorSenha != null && !gestorSenha.isBlank()
                    && (gestorSenha.length() < 8 || isKnownInsecurePassword(gestorSenha))) {
                throw new IllegalStateException(
                        "[SECURITY FAIL-FAST] GESTOR_SENHA fraca (< 8 caracteres) ou igual a senha padrão conhecida no perfil prod.");
            }
            if (!gestorJaExiste && (gestorEmail == null || gestorEmail.isBlank()
                    || gestorSenha == null || gestorSenha.isBlank())) {
                throw new IllegalStateException(
                        "[SECURITY FAIL-FAST] Nenhum Gestor cadastrado e GESTOR_EMAIL/GESTOR_SENHA ausentes no perfil prod.");
            }
            // Obrigatório em prod independentemente de trust-forwarded-headers: autentica o BFF Next.js
            // perante o backend e impede que qualquer host da rede interna forje X-Forwarded-For.
            if (internalProxySecret == null || internalProxySecret.isBlank()
                    || internalProxySecret.getBytes(StandardCharsets.UTF_8).length < 32) {
                throw new IllegalStateException(
                        "[SECURITY FAIL-FAST] INTERNAL_PROXY_SECRET obrigatório (>= 32 bytes) no perfil prod.");
            }
            if (corsAllowedOrigins == null || corsAllowedOrigins.isBlank()
                    || hasInsecureProdCorsOrigin(corsAllowedOrigins)) {
                throw new IllegalStateException(
                        "[SECURITY FAIL-FAST] CORS_ALLOWED_ORIGINS inválido em prod (não pode ser vazio, '*', nem conter localhost/127.0.0.1).");
            }
            if (isInsecureProdBaseUrl(frontendBaseUrl)) {
                throw new IllegalStateException(
                        "[SECURITY FAIL-FAST] APP_BASE_URL inválido em prod (obrigatório HTTPS público, sem localhost/127.0.0.1).");
            }
            log.info("[SECURITY AUDIT] Verificação estrita de produção concluída sem violações.");
            return;
        }

        boolean alertaDetectado = false;
        if (datasourcePassword == null || datasourcePassword.isBlank()) {
            alertaDetectado = true;
            log.warn("[SECURITY ALERT - DEV] Banco de dados sem senha (permitido apenas em dev/test).");
        }
        if (jwtSecret != null && isKnownInsecureJwtSecret(jwtSecret)) {
            alertaDetectado = true;
            log.warn("[SECURITY ALERT - DEV] Chave JWT de desenvolvimento em uso (proibida em prod).");
        }
        if (gestorSenha != null && isKnownInsecurePassword(gestorSenha)) {
            alertaDetectado = true;
            log.warn("[SECURITY ALERT - DEV] Senha de Gestor de desenvolvimento em uso (proibida em prod).");
        }
        if (!alertaDetectado) {
            log.info("[SECURITY AUDIT] Verificação de configuração concluída sem alertas.");
        }
    }

    static boolean isKnownInsecureJwtSecret(String value) {
        return value != null && KNOWN_INSECURE_JWT_SECRET_SHA256.contains(sha256Hex(value));
    }

    static boolean isKnownInsecurePassword(String value) {
        return value != null && KNOWN_INSECURE_PASSWORD_SHA256.contains(sha256Hex(value));
    }

    static boolean hasInsecureProdCorsOrigin(String origins) {
        int validCount = 0;
        for (String raw : origins.split(",")) {
            String origin = raw.trim().toLowerCase(Locale.ROOT);
            if (origin.isEmpty()) {
                continue;
            }
            validCount++;
            if (origin.equals("*")
                    || origin.contains("localhost")
                    || origin.contains("127.0.0.1")
                    || !origin.startsWith("https://")) {
                return true;
            }
        }
        return validCount == 0;
    }

    static boolean isInsecureProdBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return true;
        }
        String normalized = baseUrl.trim().toLowerCase(Locale.ROOT);
        return !normalized.startsWith("https://")
                || normalized.contains("localhost")
                || normalized.contains("127.0.0.1");
    }

    static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponível na JVM.", e);
        }
    }
}
