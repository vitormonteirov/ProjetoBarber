package dev.vitor.barbearia.ProjetoBarber.cliente;

import dev.vitor.barbearia.ProjetoBarber.exceptions.ConflictException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class ClienteService {

    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired
    public ClienteService(
            ClienteRepository clienteRepository,
            UsuarioRepository usuarioRepository,
            ApplicationEventPublisher eventPublisher) {
        this.clienteRepository = clienteRepository;
        this.usuarioRepository = usuarioRepository;
        this.eventPublisher = eventPublisher;
    }

    public ClienteService(ClienteRepository clienteRepository, UsuarioRepository usuarioRepository) {
        this(clienteRepository, usuarioRepository, null);
    }

    /** Termo mínimo para buscar (evita varrer a tabela inteira com 1 caractere). */
    static final int BUSCA_MIN_CARACTERES = 2;
    static final int BUSCA_MAX_CARACTERES = 100;

    /** Busca clientes por trecho de nome, e-mail ou telefone (dígitos), com paginação. */
    @Transactional(readOnly = true)
    public Page<ClienteModel> buscar(String termo, boolean apenasAtivos, Pageable pageable) {
        String limpo = termo == null ? "" : termo.trim();
        if (limpo.length() < BUSCA_MIN_CARACTERES) {
            throw new dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException(
                    "Informe ao menos " + BUSCA_MIN_CARACTERES + " caracteres para buscar clientes.");
        }
        if (limpo.length() > BUSCA_MAX_CARACTERES) {
            limpo = limpo.substring(0, BUSCA_MAX_CARACTERES);
        }
        String padrao = "%" + escaparLike(limpo.toLowerCase(java.util.Locale.ROOT)) + "%";
        String soDigitos = limpo.replaceAll("\\D", "");
        // Sem dígitos no termo: valor sem números, que nunca casa com o telefone normalizado.
        String digitos = soDigitos.length() >= BUSCA_MIN_CARACTERES ? "%" + soDigitos + "%" : "-";
        return clienteRepository.buscar(padrao, digitos, apenasAtivos, pageable);
    }

    private static String escaparLike(String valor) {
        return valor.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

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

    /**
     * Adquire lock pessimista (FOR UPDATE) na linha do cliente dentro da transação corrente.
     * Deve ser chamado por uma transação já aberta (propagation MANDATORY) para que o lock dure até o commit.
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void bloquearParaAtualizacao(Long clienteId) {
        if (clienteId == null) {
            return;
        }
        clienteRepository.findByIdWithLock(clienteId)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente não encontrado com ID: " + clienteId));
    }

    /**
     * Trava o cliente e confirma, já com o lock, que ele continua ativo. Usado por {@code agendar()} depois
     * do lock do barbeiro (ordem barbeiro -> cliente): serializa a reserva com {@link #excluir}, que
     * trava o mesmo registro antes de cancelar os agendamentos futuros. Sem isso, uma reserva no balcão
     * que viu o cliente ativo podia ser gravada depois da desativação e escapar do cancelamento em cascata.
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void bloquearEValidarAtivo(Long clienteId) {
        if (clienteId == null) {
            return;
        }
        bloquearParaAtualizacao(clienteId);
        boolean ativo = clienteRepository.findAtivoById(clienteId).map(Boolean.TRUE::equals).orElse(false);
        if (!ativo) {
            throw new dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException(
                    "Não é possível agendar para um cliente inativo.");
        }
    }

    @Transactional
    public ClienteModel criar(ClienteDTO dto) {
        String emailNormalizado = SecurityUtils.normalizeEmail(dto.email());
        if (emailNormalizado != null && clienteRepository.existsByEmailIgnoreCase(emailNormalizado)) {
            throw new ConflictException("Já existe um cliente cadastrado com este e-mail.");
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
                    throw new ConflictException("Este e-mail já está em uso por outra conta.");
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

    /**
     * Reativa um cliente desativado pelo Gestor (e sua conta de acesso, se houver).
     *
     * <ul>
     *   <li>Cadastros excluídos a pedido do próprio titular (LGPD art. 18, VI) foram anonimizados — o
     *       e-mail, obrigatório no cadastro, fica nulo — e NÃO podem ser reativados.</li>
     *   <li>O {@code tokenVersion} não é revertido: sessões antigas continuam revogadas e o cliente
     *       precisa entrar de novo.</li>
     *   <li>Agendamentos cancelados na desativação não são restaurados (o horário pode já ter sido ocupado).</li>
     * </ul>
     */
    @Transactional
    public ClienteModel reativar(Long id) {
        ClienteModel cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente não encontrado com ID: " + id));
        if (cliente.getEmail() == null || cliente.getEmail().isBlank()) {
            throw new ConflictException(
                    "Este cadastro foi excluído a pedido do próprio cliente (LGPD) e não pode ser reativado. "
                            + "Se ele quiser voltar, deve criar uma nova conta.");
        }
        if (Boolean.TRUE.equals(cliente.getAtivo())) {
            throw new ConflictException("Este cliente já está ativo.");
        }
        cliente.setAtivo(true);
        ClienteModel salvo = clienteRepository.save(cliente);

        usuarioRepository.findByEmailIgnoreCase(cliente.getEmail())
                .filter(usuario -> usuario.getRole() == dev.vitor.barbearia.ProjetoBarber.usuario.Role.ROLE_CLIENTE)
                .ifPresent(usuario -> {
                    usuario.setAtivo(true);
                    usuarioRepository.save(usuario);
                });
        return salvo;
    }

    /**
     * Desativa o cliente (e sua conta de acesso). Agendamentos futuros são cancelados em cascata pelo
     * listener do evento; o retorno lista esses agendamentos para o Gestor avisar o cliente.
     */
    @Transactional
    public dev.vitor.barbearia.ProjetoBarber.notificacao.DesativacaoResultadoDTO excluir(Long id) {
        // Lock no cliente: serializa com agendar() (que trava o mesmo registro e revalida "ativo").
        ClienteModel cliente = clienteRepository.findByIdWithLock(id)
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

        ClienteDesativadoEvent evento = new ClienteDesativadoEvent(cliente.getId(), cliente.getNome());
        if (eventPublisher != null) {
            eventPublisher.publishEvent(evento);
        }
        return dev.vitor.barbearia.ProjetoBarber.notificacao.DesativacaoResultadoDTO.de(evento.cancelados());
    }
}

