package dev.vitor.barbearia.ProjetoBarber.cliente;

import dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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
    public Optional<ClienteModel> buscarPorEmail(String email) {
        return clienteRepository.findByEmail(email);
    }

    @Transactional
    public ClienteModel criar(ClienteDTO dto) {
        if (dto.email() != null && clienteRepository.existsByEmail(dto.email())) {
            throw new dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException("Já existe um cliente cadastrado com este e-mail.");
        }
        ClienteModel cliente = ClienteModel.builder()
                .nome(dto.nome())
                .telefone(dto.telefone())
                .email(dto.email())
                .ativo(true)
                .build();
        return clienteRepository.save(cliente);
    }

    @Transactional
    public ClienteModel atualizar(Long id, ClienteDTO dto) {
        return clienteRepository.findById(id).map(cliente -> {
            String emailAnterior = cliente.getEmail();
            boolean trocouEmail = emailAnterior == null || !emailAnterior.equalsIgnoreCase(dto.email());
            if (trocouEmail && dto.email() != null) {
                if (clienteRepository.existsByEmail(dto.email()) || usuarioRepository.existsByEmail(dto.email())) {
                    throw new dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException("Este e-mail já está em uso por outra conta.");
                }
            }

            cliente.setNome(dto.nome());
            cliente.setTelefone(dto.telefone());
            cliente.setEmail(dto.email());
            ClienteModel salvo = clienteRepository.save(cliente);

            if (emailAnterior != null && !emailAnterior.equalsIgnoreCase(dto.email())) {
                usuarioRepository.findByEmail(emailAnterior).ifPresent(usuario -> {
                    usuario.setEmail(dto.email());
                    usuario.setNome(dto.nome());
                    usuarioRepository.save(usuario);
                });
            }
            return salvo;
        }).orElseThrow(() -> new ResourceNotFoundException("Cliente não encontrado com ID: " + id));
    }

    @Transactional
    public void excluir(Long id) {
        ClienteModel cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente não encontrado com ID: " + id));
        cliente.setAtivo(false);
        clienteRepository.save(cliente);

        if (cliente.getEmail() != null) {
            usuarioRepository.findByEmail(cliente.getEmail()).ifPresent(usuario -> {
                usuario.setAtivo(false);
                usuarioRepository.save(usuario);
            });
        }
    }
}

