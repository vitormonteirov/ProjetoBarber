package dev.vitor.barbearia.ProjetoBarber.auth;

import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteModel;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteRepository;

import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoModel;
import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoRepository;
import dev.vitor.barbearia.ProjetoBarber.agendamento.StatusAgendamento;
import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoRepository;
import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/**
 * Autoexclusão de conta pelo próprio titular (LGPD art. 18, VI; App Store 5.1.1(v); Google Play).
 *
 * <p>Fica em {@code auth/} (camada orquestradora) e não em {@code cliente/}: ela coordena cliente, usuário,
 * agendamentos e histórico, e mantê-la em {@code cliente/} criava o ciclo {@code agendamento <-> cliente}.</p>
 *
 * <p>Os dados pessoais são <b>anonimizados</b> em vez de apagados fisicamente: agendamentos passados e
 * o histórico financeiro da barbearia continuam íntegros (LGPD art. 16, II — obrigação legal/fiscal),
 * porém sem nenhum dado que identifique o titular.</p>
 */
@Service
@Slf4j
public class ExclusaoContaService {

    public static final String NOME_ANONIMO = "Cliente removido";
    static final String DOMINIO_ANONIMO = "@anonimizado.invalid";
    static final String NOTA_CANCELAMENTO = "Cancelado automaticamente: o cliente excluiu a conta.";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UsuarioRepository usuarioRepository;
    private final ClienteRepository clienteRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final AtendimentoHistoricoRepository atendimentoHistoricoRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    @Autowired
    public ExclusaoContaService(
            UsuarioRepository usuarioRepository,
            ClienteRepository clienteRepository,
            AgendamentoRepository agendamentoRepository,
            AtendimentoHistoricoRepository atendimentoHistoricoRepository,
            PasswordEncoder passwordEncoder,
            Clock clock,
            TransactionTemplate transactionTemplate) {
        this.usuarioRepository = usuarioRepository;
        this.clienteRepository = clienteRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.atendimentoHistoricoRepository = atendimentoHistoricoRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.transactionTemplate = transactionTemplate;
    }

    public ExclusaoContaService(
            UsuarioRepository usuarioRepository,
            ClienteRepository clienteRepository,
            AgendamentoRepository agendamentoRepository,
            AtendimentoHistoricoRepository atendimentoHistoricoRepository,
            PasswordEncoder passwordEncoder,
            Clock clock) {
        this(usuarioRepository, clienteRepository, agendamentoRepository, atendimentoHistoricoRepository,
                passwordEncoder, clock, null);
    }

    public void excluirPropriaConta(String emailAutenticado, String senhaAtual) {
        String emailNormalizado = SecurityUtils.normalizeEmail(emailAutenticado);
        UsuarioModel usuario = usuarioRepository.findByEmailIgnoreCase(emailNormalizado)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado."));

        if (usuario.getRole() != Role.ROLE_CLIENTE) {
            throw new AccessDeniedException(
                    "Apenas contas de cliente podem ser excluídas pelo próprio titular. Contas da equipe são gerenciadas pelo Gestor.");
        }
        // Reautenticação fora da transação de escrita para não reter conexão HikariCP durante BCrypt
        if (senhaAtual == null || !passwordEncoder.matches(senhaAtual, usuario.getSenha())) {
            throw new BusinessRuleException("A senha informada está incorreta.");
        }

        Long usuarioId = usuario.getId();
        // Senha aleatória descartada pré-calculada fora da transação
        String senhaAleatoriaHash = passwordEncoder.encode(senhaAleatoria());

        executeInTransactionWithoutResult(() -> {
            Long clienteId = clienteRepository.findByEmailIgnoreCase(emailNormalizado)
                    .map(ClienteModel::getId)
                    .orElse(null);

            if (clienteId != null) {
                // Operações em lote primeiro (limpam o contexto de persistência ao final)
                agendamentoRepository.limparNotasDoCliente(clienteId);
                atendimentoHistoricoRepository.anonimizarNomeCliente(clienteId, NOME_ANONIMO);
                cancelarAgendamentosFuturos(clienteId);
                anonimizarCliente(clienteId);
            }
            anonimizarUsuario(usuarioId, senhaAleatoriaHash);

            log.info("[LGPD] Conta de cliente anonimizada a pedido do titular (usuarioId={}, clienteId={}).",
                    usuarioId, clienteId);
        });
    }

    private void cancelarAgendamentosFuturos(Long clienteId) {
        List<AgendamentoModel> futuros = agendamentoRepository.findByClienteIdAndStatusAndDataHoraAfter(
                clienteId, StatusAgendamento.AGENDADO, LocalDateTime.now(clock));
        for (AgendamentoModel agendamento : futuros) {
            agendamento.setStatus(StatusAgendamento.CANCELADO);
            agendamento.setNotaAlteracao(NOTA_CANCELAMENTO);
        }
        agendamentoRepository.saveAll(futuros);
    }

    private void anonimizarCliente(Long clienteId) {
        clienteRepository.findById(clienteId).ifPresent(cliente -> {
            cliente.setNome(NOME_ANONIMO);
            cliente.setTelefone("");
            cliente.setEmail(null);
            cliente.setAtivo(false);
            clienteRepository.save(cliente);
        });
    }

    private void anonimizarUsuario(Long usuarioId, String senhaAleatoriaHash) {
        UsuarioModel usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado."));
        usuario.setNome(NOME_ANONIMO);
        // E-mail é NOT NULL/UNIQUE: substitui por identificador aleatório não roteável, liberando o original para novo cadastro
        usuario.setEmail("excluido-" + UUID.randomUUID() + DOMINIO_ANONIMO);
        // Senha aleatória descartada: ninguém (nem o próprio titular) consegue mais autenticar
        usuario.setSenha(senhaAleatoriaHash);
        usuario.setAtivo(false);
        // Revoga imediatamente todos os JWTs emitidos (web e mobile)
        usuario.incrementarTokenVersion();
        usuarioRepository.save(usuario);
    }

    private void executeInTransactionWithoutResult(Runnable action) {
        if (transactionTemplate == null) {
            action.run();
            return;
        }
        transactionTemplate.executeWithoutResult(status -> action.run());
    }

    private static String senhaAleatoria() {
        byte[] bytes = new byte[48];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).substring(0, 64);
    }
}
