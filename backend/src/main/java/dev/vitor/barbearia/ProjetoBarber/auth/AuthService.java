package dev.vitor.barbearia.ProjetoBarber.auth;

import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteDTO;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteService;
import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ConflictException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException;
import dev.vitor.barbearia.ProjetoBarber.security.LoginAttemptService;
import dev.vitor.barbearia.ProjetoBarber.security.SenhaPolicyValidator;
import dev.vitor.barbearia.ProjetoBarber.security.TokenService;
import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.function.Supplier;

@Service
public class AuthService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final TokenService tokenService;
    private final ClienteService clienteService;
    private final LoginAttemptService loginAttemptService;
    private final TransactionTemplate transactionTemplate;

    @Autowired
    public AuthService(
            UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            TokenService tokenService,
            ClienteService clienteService,
            LoginAttemptService loginAttemptService,
            TransactionTemplate transactionTemplate) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.tokenService = tokenService;
        this.clienteService = clienteService;
        this.loginAttemptService = loginAttemptService;
        this.transactionTemplate = transactionTemplate;
    }

    public AuthService(
            UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            TokenService tokenService,
            ClienteService clienteService) {
        this(usuarioRepository, passwordEncoder, authenticationManager, tokenService, clienteService, null, null);
    }

    public LoginResponseDTO registrar(RegistroDTO dto) {
        String emailNormalizado = SecurityUtils.normalizeEmail(dto.email());
        if (emailNormalizado == null) {
            throw new BusinessRuleException("E-mail inválido.");
        }
        // Sincroniza entidade ClienteModel (telefone obrigatório e real; nunca gravar dado fictício — LGPD art. 6º, V)
        if (dto.telefone() == null || dto.telefone().isBlank()) {
            throw new BusinessRuleException("O telefone (WhatsApp) é obrigatório.");
        }
        SenhaPolicyValidator.validar(dto.senha());

        if (usuarioRepository.existsByEmailIgnoreCase(emailNormalizado)) {
            throw new ConflictException("Já existe um usuário cadastrado com este e-mail.");
        }

        // BCrypt fora da transação SQL para não reter conexão do pool HikariCP durante trabalho de CPU
        String senhaHash = passwordEncoder.encode(dto.senha());

        UsuarioModel salvo = executeInTransaction(() -> {
            if (usuarioRepository.existsByEmailIgnoreCase(emailNormalizado)) {
                throw new ConflictException("Já existe um usuário cadastrado com este e-mail.");
            }

            // Regra de Segurança: Todo usuário que se cadastra publicamente é estritamente ROLE_CLIENTE por padrão
            UsuarioModel usuario = UsuarioModel.builder()
                    .nome(dto.nome().trim())
                    .email(emailNormalizado)
                    .senha(senhaHash)
                    .role(Role.ROLE_CLIENTE)
                    .ativo(true)
                    .tokenVersion(0)
                    .build();

            UsuarioModel criado = usuarioRepository.save(usuario);
            clienteService.criar(new ClienteDTO(dto.nome().trim(), dto.telefone().trim(), emailNormalizado));
            return criado;
        });

        String token = tokenService.gerarToken(salvo);
        return new LoginResponseDTO(token, salvo.getId(), salvo.getNome(), salvo.getEmail(), salvo.getRole());
    }

    public LoginResponseDTO login(LoginDTO dto) {
        String emailNormalizado = SecurityUtils.normalizeEmail(dto.email());
        if (loginAttemptService != null) {
            loginAttemptService.reservarTentativa(emailNormalizado);
        }

        var authToken = new UsernamePasswordAuthenticationToken(emailNormalizado, dto.senha());
        final org.springframework.security.core.Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(authToken);
        } catch (AuthenticationException ex) {
            if (loginAttemptService != null) {
                loginAttemptService.registrarFalhaReservada();
                // Se esta falha iniciou uma espera, já informa o tempo (429) em vez de um 401 genérico
                loginAttemptService.verificarNaoBloqueado(emailNormalizado);
            }
            throw ex;
        }

        if (loginAttemptService != null) {
            loginAttemptService.registrarSucesso(emailNormalizado);
        }

        UsuarioModel usuario = (UsuarioModel) authentication.getPrincipal();
        String token = tokenService.gerarToken(usuario);

        return new LoginResponseDTO(token, usuario.getId(), usuario.getNome(), usuario.getEmail(), usuario.getRole());
    }

    /**
     * Renova o token preservando o instante do login original. Sessões mais antigas que a idade máxima
     * configurada (api.security.token.max-session-days) exigem novo login, para que um token vazado
     * não possa ser renovado indefinidamente.
     */
    @Transactional(readOnly = true)
    public LoginResponseDTO renovarSessao(String email, Instant authTimeOriginal) {
        if (tokenService.sessaoExcedeuIdadeMaxima(authTimeOriginal)) {
            throw new CredentialsExpiredException("Sua sessão expirou. Faça login novamente.");
        }
        String emailNormalizado = SecurityUtils.normalizeEmail(email);
        UsuarioModel usuario = usuarioRepository.findByEmailIgnoreCase(emailNormalizado)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado."));
        if (Boolean.FALSE.equals(usuario.getAtivo())) {
            throw new AccessDeniedException("Sua conta está desativada.");
        }
        String novoToken = tokenService.gerarToken(usuario, authTimeOriginal);
        return new LoginResponseDTO(novoToken, usuario.getId(), usuario.getNome(), usuario.getEmail(), usuario.getRole());
    }

    public void alterarSenha(String email, AlterarSenhaDTO dto) {
        SenhaPolicyValidator.validar(dto.novaSenha());
        if (dto.novaSenha().equals(dto.senhaAtual())) {
            throw new BusinessRuleException("A nova senha deve ser diferente da senha atual.");
        }

        String emailNormalizado = SecurityUtils.normalizeEmail(email);
        UsuarioModel usuarioAtual = usuarioRepository.findByEmailIgnoreCase(emailNormalizado)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado."));

        // Validação e hash BCrypt executam fora da transação de escrita no banco
        if (!passwordEncoder.matches(dto.senhaAtual(), usuarioAtual.getSenha())) {
            throw new BusinessRuleException("A senha atual informada está incorreta.");
        }
        String novaSenhaHash = passwordEncoder.encode(dto.novaSenha());

        executeInTransactionWithoutResult(() -> {
            UsuarioModel usuario = usuarioRepository.findByEmailIgnoreCase(emailNormalizado)
                    .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado."));
            usuario.setSenha(novaSenhaHash);
            usuario.incrementarTokenVersion();
            usuarioRepository.save(usuario);
        });
    }

    @Transactional
    public void revogarSessoes(String email) {
        String emailNormalizado = SecurityUtils.normalizeEmail(email);
        usuarioRepository.findByEmailIgnoreCase(emailNormalizado).ifPresent(usuario -> {
            usuario.incrementarTokenVersion();
            usuarioRepository.save(usuario);
        });
    }

    private <T> T executeInTransaction(Supplier<T> action) {
        if (transactionTemplate == null) {
            return action.get();
        }
        return transactionTemplate.execute(status -> action.get());
    }

    private void executeInTransactionWithoutResult(Runnable action) {
        if (transactionTemplate == null) {
            action.run();
            return;
        }
        transactionTemplate.executeWithoutResult(status -> action.run());
    }
}
