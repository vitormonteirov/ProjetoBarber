package dev.vitor.barbearia.ProjetoBarber.gestor;

import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroDTO;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroMapper;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroModel;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroResponseDTO;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroService;
import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ConflictException;
import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GestorBarbeiroService {

    private final UsuarioRepository usuarioRepository;
    private final BarbeiroService barbeiroService;
    private final BarbeiroMapper barbeiroMapper;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public BarbeiroResponseDTO cadastrarBarbeiroComAcesso(CriarBarbeiroUserDTO dto) {
        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(dto.email());
        if (emailNormalizado == null) {
            throw new BusinessRuleException("E-mail inválido.");
        }
        if (usuarioRepository.existsByEmailIgnoreCase(emailNormalizado)) {
            throw new ConflictException("Já existe um usuário cadastrado com este e-mail.");
        }

        // 1. Cria a conta de acesso com ROLE_BARBEIRO (atribuída única e exclusivamente pelo Gestor)
        UsuarioModel usuario = UsuarioModel.builder()
                .nome(dto.nome().trim())
                .email(emailNormalizado)
                .senha(passwordEncoder.encode(dto.senha()))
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
    }

    @Transactional
    public BarbeiroResponseDTO atualizarComissao(Long barbeiroId, AtualizarComissaoBarbeiroDTO dto) {
        BarbeiroModel barbeiro = barbeiroService.atualizarPercentualComissao(barbeiroId, dto.percentualComissao());
        return barbeiroMapper.toResponseDTO(barbeiro);
    }
}
