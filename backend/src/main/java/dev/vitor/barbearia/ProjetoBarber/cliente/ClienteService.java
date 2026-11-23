package dev.vitor.barbearia.ProjetoBarber.cliente;

import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ClienteService {

    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;

    @Transactional(readOnly = true)
    public Page<ClienteModel> listarAtivos(Pageable pageable) {
        return clienteRepository.findByAtivoTrue(pageable);
    }

    @Transactional(readOnly = true)
    public Page<ClienteModel> listarTodos(Pageable pageable) {
        return clienteRepository.findAll(pageable);
    }

    @Transactional(readOnly = true)
    public Optional<ClienteModel> buscarPorId(Long id) {
        return clienteRepository.findById(id);
    }

    @Transactional(readOnly = true)
    public Optional<ClienteModel> buscarPorIdAutorizado(Long id, UserDetails usuarioAutenticado) {
        SecurityUtils.requireAuthenticated(usuarioAutenticado);
        return clienteRepository.findById(id).map(cliente -> {
            validarTitularidadeOuGestor(cliente, usuarioAutenticado);
            return cliente;
        });
    }

    @Transactional(readOnly = true)
    public Optional<ClienteModel> buscarPorEmail(String email) {
        String emailNormalizado = SecurityUtils.normalizeEmail(email);
        if (emailNormalizado == null) {
            return Optional.empty();
        }
        return clienteRepository.findByEmailIgnoreCase(emailNormalizado);
    }

    @Transactional
    public ClienteModel criar(ClienteDTO dto) {
        String emailNormalizado = SecurityUtils.normalizeEmail(dto.email());
        if (emailNormalizado != null && clienteRepository.existsByEmailIgnoreCase(emailNormalizado)) {
            throw new BusinessRuleException("Já existe um cliente cadastrado com este e-mail.");
        }
        ClienteModel cliente = ClienteModel.builder()
                .nome(dto.nome().trim())
                .telefone(dto.telefone().trim())
                .email(emailNormalizado)
                .ativo(true)
                .build();
        return clienteRepository.save(cliente);
    }

    @Transactional
    public ClienteModel atualizar(Long id, ClienteDTO dto, UserDetails usuarioAutenticado) {
        SecurityUtils.requireAuthenticated(usuarioAutenticado);
        return atualizarComValidacao(id, dto, usuarioAutenticado);
    }

    @Transactional
    public ClienteModel atualizar(Long id, ClienteDTO dto) {
        return atualizarComValidacao(id, dto, null);
    }

    private ClienteModel atualizarComValidacao(Long id, ClienteDTO dto, UserDetails usuarioAutenticado) {
        return clienteRepository.findById(id).map(cliente -> {
            if (usuarioAutenticado != null) {
                validarTitularidadeOuGestor(cliente, usuarioAutenticado);
            }

            String emailAnterior = SecurityUtils.normalizeEmail(cliente.getEmail());
            String emailNovo = SecurityUtils.normalizeEmail(dto.email());
            boolean trocouEmail = emailAnterior == null
                    ? emailNovo != null
                    : !emailAnterior.equalsIgnoreCase(emailNovo);
            if (trocouEmail && emailNovo != null) {
                if (clienteRepository.existsByEmailIgnoreCase(emailNovo)
                        || usuarioRepository.existsByEmailIgnoreCase(emailNovo)) {
                    throw new BusinessRuleException("Este e-mail já está em uso por outra conta.");
                }
            }

            String nomeNormalizado = dto.nome().trim();
            cliente.setNome(nomeNormalizado);
            cliente.setTelefone(dto.telefone().trim());
            cliente.setEmail(emailNovo);
            ClienteModel salvo = clienteRepository.save(cliente);

            if (emailAnterior != null) {
                usuarioRepository.findByEmailIgnoreCase(emailAnterior).ifPresent(usuario -> {
                    boolean alterouUsuario = false;
                    if (!nomeNormalizado.equals(usuario.getNome())) {
                        usuario.setNome(nomeNormalizado);
                        alterouUsuario = true;
                    }
                    if (trocouEmail && emailNovo != null) {
                        usuario.setEmail(emailNovo);
                        usuario.incrementarTokenVersion();
                        alterouUsuario = true;
                    }
                    if (alterouUsuario) {
                        usuarioRepository.save(usuario);
                    }
                });
            }
            return salvo;
        }).orElseThrow(() -> new ResourceNotFoundException("Cliente não encontrado com ID: " + id));
    }

    private void validarTitularidadeOuGestor(ClienteModel cliente, UserDetails usuarioAutenticado) {
        boolean isGestor = SecurityUtils.isGestor(usuarioAutenticado);
        String emailCliente = SecurityUtils.normalizeEmail(cliente.getEmail());
        String emailAutenticado = SecurityUtils.normalizeEmail(usuarioAutenticado.getUsername());
        if (!isGestor && (emailCliente == null || !emailCliente.equals(emailAutenticado))) {
            throw new AccessDeniedException("Acesso negado: você só pode consultar ou alterar os seus próprios dados cadastrais.");
        }
    }

    @Transactional
    public void excluir(Long id) {
        ClienteModel cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente não encontrado com ID: " + id));
        cliente.setAtivo(false);
        clienteRepository.save(cliente);

        if (cliente.getEmail() != null) {
            usuarioRepository.findByEmailIgnoreCase(cliente.getEmail()).ifPresent(usuario -> {
                usuario.setAtivo(false);
                usuario.incrementarTokenVersion();
                usuarioRepository.save(usuario);
            });
        }
    }
}

