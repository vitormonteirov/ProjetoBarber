package dev.vitor.barbearia.ProjetoBarber.senha;

import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException;
import dev.vitor.barbearia.ProjetoBarber.security.LoginAttemptService;
import dev.vitor.barbearia.ProjetoBarber.security.SenhaPolicyValidator;
import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Recuperação de senha por link de uso único.
 * <ul>
 *     <li><b>Autoatendimento</b> ({@code POST /api/auth/esqueci-senha}): envia o link por e-mail. A
 *     resposta é sempre a mesma, exista ou não a conta, para não revelar quais e-mails estão cadastrados.</li>
 *     <li><b>Gestor</b> ({@code POST /api/gestor/usuarios/link-redefinicao-senha}): gera o link para o
 *     Gestor enviar por outro canal (WhatsApp/balcão). Funciona mesmo sem e-mail configurado.</li>
 * </ul>
 * O token tem 256 bits aleatórios, só o hash SHA-256 é salvo, vale uma única vez e expira. Ao redefinir,
 * todas as sessões do usuário são revogadas ({@code tokenVersion}).
 */
@Service
@Slf4j
public class RedefinicaoSenhaService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String MENSAGEM_LINK_INVALIDO =
            "Este link de redefinição é inválido ou expirou. Solicite um novo link.";

    private final UsuarioRepository usuarioRepository;
    private final TokenRedefinicaoSenhaRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;
    private final LoginAttemptService loginAttemptService;
    private final String frontendBaseUrl;
    private final long validadeAutoatendimentoMinutos;
    private final long validadeGestorHoras;
    private final int maxSolicitacoesPorHora;

    @Autowired
    public RedefinicaoSenhaService(
            UsuarioRepository usuarioRepository,
            TokenRedefinicaoSenhaRepository tokenRepository,
            PasswordEncoder passwordEncoder,
            ApplicationEventPublisher eventPublisher,
            Clock clock,
            TransactionTemplate transactionTemplate,
            LoginAttemptService loginAttemptService,
            @Value("${app.frontend.base-url:http://localhost:3000}") String frontendBaseUrl,
            @Value("${app.senha.redefinicao.validade-minutos:30}") long validadeAutoatendimentoMinutos,
            @Value("${app.senha.redefinicao.validade-gestor-horas:24}") long validadeGestorHoras,
            @Value("${app.senha.redefinicao.max-solicitacoes-por-hora:3}") int maxSolicitacoesPorHora) {
        this.usuarioRepository = usuarioRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.transactionTemplate = transactionTemplate;
        this.loginAttemptService = loginAttemptService;
        this.frontendBaseUrl = frontendBaseUrl.replaceAll("/+$", "");
        this.validadeAutoatendimentoMinutos = validadeAutoatendimentoMinutos;
        this.validadeGestorHoras = validadeGestorHoras;
        this.maxSolicitacoesPorHora = maxSolicitacoesPorHora;
    }

    public RedefinicaoSenhaService(
            UsuarioRepository usuarioRepository,
            TokenRedefinicaoSenhaRepository tokenRepository,
            PasswordEncoder passwordEncoder,
            ApplicationEventPublisher eventPublisher,
            Clock clock,
            String frontendBaseUrl,
            long validadeAutoatendimentoMinutos,
            long validadeGestorHoras,
            int maxSolicitacoesPorHora) {
        this(usuarioRepository, tokenRepository, passwordEncoder, eventPublisher, clock, null, null,
                frontendBaseUrl, validadeAutoatendimentoMinutos, validadeGestorHoras, maxSolicitacoesPorHora);
    }

    /**
     * Autoatendimento: se houver conta ativa com o e-mail, cria um link e agenda o envio por e-mail
     * (após o commit, de forma assíncrona). Nunca informa ao chamador se a conta existe.
     */
    @Transactional
    public void solicitarPorEmail(String email) {
        String emailNormalizado = SecurityUtils.normalizeEmail(email);
        if (emailNormalizado == null) {
            return;
        }
        Optional<UsuarioModel> encontrado = usuarioRepository.findByEmailIgnoreCase(emailNormalizado);
        if (encontrado.isEmpty() || !encontrado.get().isEnabled()) {
            log.info("[SENHA] Solicitação de redefinição para e-mail sem conta ativa: {}",
                    SecurityUtils.maskEmail(emailNormalizado));
            return;
        }
        UsuarioModel usuario = encontrado.get();

        LocalDateTime agora = LocalDateTime.now(clock);
        long recentes = tokenRepository.countByUsuarioIdAndOrigemAndCriadoEmAfter(
                usuario.getId(), TokenRedefinicaoSenhaModel.Origem.AUTOATENDIMENTO, agora.minusHours(1));
        if (recentes >= maxSolicitacoesPorHora) {
            // Evita que alguém use o formulário para inundar a caixa de e-mail de terceiros
            log.warn("[SENHA] Limite de solicitações de redefinição atingido para {}",
                    SecurityUtils.maskEmail(emailNormalizado));
            return;
        }

        String token = criarToken(usuario, TokenRedefinicaoSenhaModel.Origem.AUTOATENDIMENTO,
                agora, agora.plusMinutes(validadeAutoatendimentoMinutos));
        eventPublisher.publishEvent(new RedefinicaoSenhaSolicitadaEvent(
                usuario.getEmail(), usuario.getNome(), montarLink(token), validadeAutoatendimentoMinutos));
    }

    /**
     * Gestor: gera um link para o Gestor repassar ao usuário. Não se aplica a contas de Gestor
     * (o Gestor troca a própria senha pelo fluxo normal), para limitar o impacto de uma sessão de
     * Gestor comprometida.
     */
    @Transactional
    public LinkRedefinicaoResponseDTO gerarLinkPeloGestor(String email) {
        String emailNormalizado = SecurityUtils.normalizeEmail(email);
        UsuarioModel usuario = Optional.ofNullable(emailNormalizado)
                .flatMap(usuarioRepository::findByEmailIgnoreCase)
                .orElseThrow(() -> new ResourceNotFoundException("Nenhum usuário encontrado com este e-mail."));
        if (usuario.getRole() == Role.ROLE_GESTOR) {
            throw new BusinessRuleException("Não é possível gerar link de redefinição para contas de Gestor.");
        }
        if (!usuario.isEnabled()) {
            throw new BusinessRuleException("Esta conta está desativada. Reative-a antes de redefinir a senha.");
        }

        LocalDateTime agora = LocalDateTime.now(clock);
        LocalDateTime expiraEm = agora.plusHours(validadeGestorHoras);
        String token = criarToken(usuario, TokenRedefinicaoSenhaModel.Origem.GESTOR, agora, expiraEm);
        log.info("[SENHA] Gestor gerou link de redefinição para {}", SecurityUtils.maskEmail(usuario.getEmail()));
        return new LinkRedefinicaoResponseDTO(montarLink(token), usuario.getNome(), expiraEm);
    }

    /** Valida o link e troca a senha. Revoga as sessões abertas e encerra a espera de login da conta. */
    public void redefinir(String token, String novaSenha) {
        if (token == null || token.isBlank()) {
            throw new BusinessRuleException(MENSAGEM_LINK_INVALIDO);
        }
        SenhaPolicyValidator.validar(novaSenha);

        String tokenHash = hash(token.trim());

        // Pré-validação barata (SHA-256 + leitura sem lock) ANTES do BCrypt: o endpoint é público, e
        // calcular BCrypt para qualquer token inventado daria trabalho de CPU de graça a um atacante.
        // A validação definitiva continua abaixo, sob lock pessimista, dentro da transação.
        LocalDateTime agoraPreCheck = LocalDateTime.now(clock);
        boolean tokenUtilizavel = tokenRepository.findByTokenHash(tokenHash)
                .filter(t -> t.isUtilizavel(agoraPreCheck))
                .isPresent();
        if (!tokenUtilizavel) {
            throw new BusinessRuleException(MENSAGEM_LINK_INVALIDO);
        }

        // BCrypt fora da transação para não segurar lock pessimista/conexão JDBC durante o hashing
        String novaSenhaHash = passwordEncoder.encode(novaSenha);

        Supplier<String> acao = () -> {
            LocalDateTime agora = LocalDateTime.now(clock);
            TokenRedefinicaoSenhaModel registro = tokenRepository.findByTokenHashComLock(tokenHash)
                    .filter(t -> t.isUtilizavel(agora))
                    .orElseThrow(() -> new BusinessRuleException(MENSAGEM_LINK_INVALIDO));

            UsuarioModel usuario = usuarioRepository.findById(registro.getUsuarioId())
                    .filter(UsuarioModel::isEnabled)
                    .orElseThrow(() -> new BusinessRuleException(MENSAGEM_LINK_INVALIDO));

            usuario.setSenha(novaSenhaHash);
            usuario.incrementarTokenVersion();
            usuarioRepository.save(usuario);

            registro.setUsadoEm(agora);
            tokenRepository.save(registro);
            tokenRepository.invalidarAbertosDoUsuario(usuario.getId(), agora);
            log.info("[SENHA] Senha redefinida via link ({}) para {}",
                    registro.getOrigem(), SecurityUtils.maskEmail(usuario.getEmail()));
            return usuario.getEmail();
        };

        String email = transactionTemplate == null
                ? acao.get()
                : transactionTemplate.execute(status -> acao.get());

        // Só após o commit: se a troca de senha falhar, a espera continua valendo
        if (loginAttemptService != null) {
            loginAttemptService.limparTentativas(email);
        }
    }

    private String criarToken(UsuarioModel usuario, TokenRedefinicaoSenhaModel.Origem origem,
                              LocalDateTime agora, LocalDateTime expiraEm) {
        // Só o link mais recente vale
        tokenRepository.invalidarAbertosDoUsuario(usuario.getId(), agora);

        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        tokenRepository.save(TokenRedefinicaoSenhaModel.builder()
                .usuarioId(usuario.getId())
                .tokenHash(hash(token))
                .origem(origem)
                .criadoEm(agora)
                .expiraEm(expiraEm)
                .build());
        return token;
    }

    /**
     * O token vai no fragmento (#) da URL: o navegador não o envia ao servidor, então ele não aparece
     * em logs de acesso do proxy/servidor nem no cabeçalho Referer.
     */
    private String montarLink(String token) {
        return frontendBaseUrl + "/redefinir-senha#token=" + token;
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponível na JVM.", e);
        }
    }
}
