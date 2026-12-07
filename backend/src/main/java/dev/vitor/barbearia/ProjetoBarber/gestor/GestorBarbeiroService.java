package dev.vitor.barbearia.ProjetoBarber.gestor;

import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroDTO;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroMapper;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroModel;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroResponseDTO;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroService;
import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ConflictException;
import dev.vitor.barbearia.ProjetoBarber.security.SenhaPolicyValidator;
import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Supplier;

@Service
public class GestorBarbeiroService {

    private final UsuarioRepository usuarioRepository;
    private final BarbeiroService barbeiroService;
    private final BarbeiroMapper barbeiroMapper;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;

    @Autowired
    public GestorBarbeiroService(
            UsuarioRepository usuarioRepository,
            BarbeiroService barbeiroService,
            BarbeiroMapper barbeiroMapper,
            PasswordEncoder passwordEncoder,
            TransactionTemplate transactionTemplate) {
        this.usuarioRepository = usuarioRepository;
        this.barbeiroService = barbeiroService;
        this.barbeiroMapper = barbeiroMapper;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = transactionTemplate;
    }

    public GestorBarbeiroService(
            UsuarioRepository usuarioRepository,
            BarbeiroService barbeiroService,
            BarbeiroMapper barbeiroMapper,
            PasswordEncoder passwordEncoder) {
        this(usuarioRepository, barbeiroService, barbeiroMapper, passwordEncoder, null);
    }

    public BarbeiroResponseDTO cadastrarBarbeiroComAcesso(CriarBarbeiroUserDTO dto) {
        String emailNormalizado = SecurityUtils.normalizeEmail(dto.email());
        if (emailNormalizado == null) {
            throw new BusinessRuleException("E-mail inválido.");
        }
        SenhaPolicyValidator.validar(dto.senha());
        if (usuarioRepository.existsByEmailIgnoreCase(emailNormalizado)) {
            throw new ConflictException("Já existe um usuário cadastrado com este e-mail.");
        }

        // BCrypt fora da transação para não reter conexão JDBC durante o hashing
        String senhaHash = passwordEncoder.encode(dto.senha());

        return executeInTransaction(() -> {
            if (usuarioRepository.existsByEmailIgnoreCase(emailNormalizado)) {
                throw new ConflictException("Já existe um usuário cadastrado com este e-mail.");
            }

            // 1. Cria a conta de acesso com ROLE_BARBEIRO (atribuída única e exclusivamente pelo Gestor)
            UsuarioModel usuario = UsuarioModel.builder()
                    .nome(dto.nome().trim())
                    .email(emailNormalizado)
                    .senha(senhaHash)
                    .role(Role.ROLE_BARBEIRO)
                    .ativo(true)
                    .tokenVersion(0)
                    .build();
            usuarioRepository.save(usuario);

            // 2. Cria a entidade de domínio BarbeiroModel com expediente e pausa configurados
            BarbeiroModel barbeiro = barbeiroService.criar(new BarbeiroDTO(
                    dto.nome().trim(),
                    emailNormalizado,
                    dto.telefone().trim(),
                    dto.horarioInicioExpediente(),
                    dto.horarioFimExpediente(),
                    dto.horarioInicioPausa(),
                    dto.horarioFimPausa()
            ));
            if (dto.percentualComissao() != null) {
                barbeiro = barbeiroService.atualizarPercentualComissao(barbeiro.getId(), dto.percentualComissao());
            }

            return barbeiroMapper.toResponseDTO(barbeiro);
        });
    }

    @Transactional
    public BarbeiroResponseDTO atualizarComissao(Long barbeiroId, AtualizarComissaoBarbeiroDTO dto) {
        BarbeiroModel barbeiro = barbeiroService.atualizarPercentualComissao(barbeiroId, dto.percentualComissao());
        return barbeiroMapper.toResponseDTO(barbeiro);
    }

    private <T> T executeInTransaction(Supplier<T> action) {
        if (transactionTemplate == null) {
            return action.get();
        }
        return transactionTemplate.execute(status -> action.get());
    }
}
