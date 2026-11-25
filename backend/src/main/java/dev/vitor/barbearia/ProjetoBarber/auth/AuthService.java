package dev.vitor.barbearia.ProjetoBarber.auth;

import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteDTO;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteService;
import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ConflictException;
import dev.vitor.barbearia.ProjetoBarber.security.TokenService;
import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final TokenService tokenService;
    private final ClienteService clienteService;

    @Transactional
    public LoginResponseDTO registrar(RegistroDTO dto) {
        String emailNormalizado = SecurityUtils.normalizeEmail(dto.email());
        if (emailNormalizado == null) {
            throw new BusinessRuleException("E-mail inválido.");
        }
        if (usuarioRepository.existsByEmailIgnoreCase(emailNormalizado)) {
            throw new ConflictException("Já existe um usuário cadastrado com este e-mail.");
        }

        // Regra de Segurança: Todo usuário que se cadastra publicamente é estritamente ROLE_CLIENTE por padrão
        UsuarioModel usuario = UsuarioModel.builder()
                .nome(dto.nome().trim())
                .email(emailNormalizado)
                .senha(passwordEncoder.encode(dto.senha()))
                .role(Role.ROLE_CLIENTE)
                .ativo(true)
                .tokenVersion(0)
                .build();

        UsuarioModel salvo = usuarioRepository.save(usuario);

        // Sincroniza entidade ClienteModel (telefone obrigatório e real; nunca gravar dado fictício — LGPD art. 6º, V)
        if (dto.telefone() == null || dto.telefone().isBlank()) {
            throw new BusinessRuleException("O telefone (WhatsApp) é obrigatório.");
        }
        clienteService.criar(new ClienteDTO(dto.nome().trim(), dto.telefone().trim(), emailNormalizado));

        String token = tokenService.gerarToken(salvo);
        return new LoginResponseDTO(token, salvo.getId(), salvo.getNome(), salvo.getEmail(), salvo.getRole());
    }

    public LoginResponseDTO login(LoginDTO dto) {
        String emailNormalizado = SecurityUtils.normalizeEmail(dto.email());
        var authToken = new UsernamePasswordAuthenticationToken(emailNormalizado, dto.senha());
        var authentication = authenticationManager.authenticate(authToken);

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
                .orElseThrow(() -> new dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException("Usuário não encontrado."));
        if (Boolean.FALSE.equals(usuario.getAtivo())) {
            throw new org.springframework.security.access.AccessDeniedException("Sua conta está desativada.");
        }
        String novoToken = tokenService.gerarToken(usuario, authTimeOriginal);
        return new LoginResponseDTO(novoToken, usuario.getId(), usuario.getNome(), usuario.getEmail(), usuario.getRole());
    }

    @Transactional
    public void alterarSenha(String email, AlterarSenhaDTO dto) {
        String emailNormalizado = SecurityUtils.normalizeEmail(email);
        UsuarioModel usuario = usuarioRepository.findByEmailIgnoreCase(emailNormalizado)
                .orElseThrow(() -> new dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException("Usuário não encontrado."));
        if (!passwordEncoder.matches(dto.senhaAtual(), usuario.getSenha())) {
            throw new BusinessRuleException("A senha atual informada está incorreta.");
        }
        usuario.setSenha(passwordEncoder.encode(dto.novaSenha()));
        usuario.incrementarTokenVersion();
        usuarioRepository.save(usuario);
    }

    @Transactional
    public void revogarSessoes(String email) {
        String emailNormalizado = SecurityUtils.normalizeEmail(email);
        usuarioRepository.findByEmailIgnoreCase(emailNormalizado).ifPresent(usuario -> {
            usuario.incrementarTokenVersion();
            usuarioRepository.save(usuario);
        });
    }
}
